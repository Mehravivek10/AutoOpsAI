"""Local-only burst benchmark. Every invocation creates a fresh database and loopback fixture."""
import argparse, hashlib, base64, json, math, os, secrets, shutil
import statistics, subprocess as sp, tempfile, threading, time, urllib.request, uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

class Fixture(BaseHTTPRequestHandler):
    def do_HEAD(self):
        time.sleep(.04)
        self.send_response(503 if self.path == 'http://fixture.autoops.test/fail' else 200)
        self.end_headers()
    def log_message(self,*args): pass

def call(port,path,token='',body=None):
    req=urllib.request.Request(f'http://127.0.0.1:{port}'+path,
        None if body is None else json.dumps(body).encode(),
        {'Content-Type':'application/json','X-AutoOps-Auth':'1','Authorization':'Bearer '+token})
    return urllib.request.urlopen(req,timeout=5).read().decode()

def sql(statement):
    return sp.run(['psql','-XAtq','-v','ON_ERROR_STOP=1','-d',database],input=statement,text=True,
                  stdout=sp.PIPE,check=True).stdout.strip()

def start(port,jar,proxy,workers):
    env=dict(os.environ,DB_URL='jdbc:postgresql://127.0.0.1:'+os.getenv('PGPORT','5432')+'/'+database,PORT=str(port),
             SERVER_ADDRESS='127.0.0.1',APP_CATALOG_ENABLED='false',APP_ENGINE_WORKERS=str(workers),
             APP_MONITOR_EGRESS_PROXY=f'http://127.0.0.1:{proxy}',APP_MONITOR_ALLOWED_HOSTS='fixture.autoops.test',
             APP_ENGINE_FAILURES='1',JWT_SECRET=jwt,APP_METRICS_TOKEN=scrape)
    java=Path(os.environ['JAVA_HOME'])/'bin/java'
    proc=sp.Popen([java,'-Xmx240m','-XX:ActiveProcessorCount=3','-jar',jar],env=env,
                  stdout=open(logs/f'{port}.log','w'),stderr=sp.STDOUT)
    processes.append(proc)
    for _ in range(100):
        if proc.poll() is not None: break
        try:
            if json.loads(call(port,'/actuator/health'))['status']=='UP': return
        except OSError: pass
        time.sleep(.5)
    raise RuntimeError(f'startup failed, see {logs}')

def create_actor():
    code=secrets.token_hex(32)
    digest=base64.urlsafe_b64encode(hashlib.sha256(code.encode()).digest()).decode().rstrip('=')
    sql(f"INSERT INTO beta_invitations(token_digest,username,expires_at) VALUES ('{digest}','loadowner',now()+interval '5 min');")
    token=json.loads(call(8211,'/api/auth/register',body=dict(username='loadowner',password=secrets.token_hex(18)+'!A',invitationCode=code)))['accessToken']
    org=sql("SELECT id FROM organizations WHERE personal_owner_id=1;")
    return token,org

def p95(values): return round(sorted(values)[math.ceil(.95*len(values))-1],2) if values else None

def stage(n,token,org,baseline):
    if shutil.disk_usage('.').free<1200*1024**2: raise RuntimeError('disk safety limit')
    # Ten monitors per synthetic owner, a single simultaneous due time and one check per resource.
    sql(f"""
    UPDATE resources SET status='INACTIVE' WHERE status='ACTIVE';
    INSERT INTO users(username,password,roles) SELECT 's{n}_'||i,'disabled','ROLE_USER' FROM generate_series(1,{n//10}) g(i);
    INSERT INTO organizations(id,name,personal_owner_id)
      SELECT gen_random_uuid(),username,id FROM users WHERE username LIKE 's{n}\\_%';
    INSERT INTO organization_memberships SELECT id,personal_owner_id,'OWNER' FROM organizations WHERE name LIKE 's{n}\\_%';
    INSERT INTO resources(id,user_id,resource_name,resource_type,resource_url,status,monitoring_frequency)
      SELECT gen_random_uuid(),CASE WHEN u.username='s{n}_1' THEN 1 ELSE u.id END,'burst','WEBSITE','http://fixture.autoops.test/'||
        CASE WHEN i=1 THEN 'fail' ELSE 'ok' END,'ACTIVE',3600
      FROM users u CROSS JOIN generate_series(1,10) g(i) WHERE username LIKE 's{n}\\_%';
    """)
    start_at=time.monotonic()
    api=[]; cpu=[]; rss=[]; pool=[]; busy=[]; backlog=[]; query=[]
    procids=','.join(str(p.pid) for p in processes)
    while time.monotonic()-start_at<200:
        line=sql("""SELECT count(*) FILTER(WHERE j.due_at<=now() AND lease_id IS NULL),
          count(lease_id),count(last_check) FROM monitor_jobs j JOIN resources r ON r.id=j.resource_id WHERE status='ACTIVE';""")
        ready,running,done=map(int,line.split('|'))
        busy.append(running);backlog.append(ready)
        ps=sp.check_output(['ps','-p',procids,'-o','%cpu=,rss='],text=True)
        usage=[list(map(float,line.split())) for line in ps.splitlines()]
        cpu.append(sum(x[0] for x in usage));rss.append(sum(x[1] for x in usage)/1024)
        t=time.monotonic()
        snapshot=json.loads(call(8211,'/api/v1/organizations/'+org+'/overview',token))
        if len(snapshot['data']['monitors'])<10: raise RuntimeError('Missing monitored workspace')
        api.append((time.monotonic()-t)*1000)
        if not baseline:
            counts=[]
            for port in (8211,8212):
                body=call(port,'/actuator/prometheus',scrape)
                counts.extend(float(x.split()[-1]) for x in body.splitlines() if x.startswith('hikaricp_connections_active{'))
            if counts: pool.append(sum(counts))
        if done==n: break
        time.sleep(.25)
    elapsed=time.monotonic()-start_at
    report=json.loads(sql("""SELECT json_build_object(
        'runs',count(*),'targets_failed',count(*) FILTER(WHERE m.outcome='FAIL'),
        'duplicates',count(*)-count(distinct m.resource_id),
        'p95_due_to_result_ms',round((1000*percentile_cont(.95) within group(order by extract(epoch from m.observed_at-r.created_at)))::numeric,2),
        'p95_incident_ms',round((1000*percentile_cont(.95) within group(order by extract(epoch from i.updated_at-m.observed_at)))::numeric,2))
        FROM resources r JOIN monitor_runs m ON m.resource_id=r.id
        LEFT JOIN monitor_incidents i ON i.resource_id=r.id WHERE r.status='ACTIVE';"""))
    if not baseline:
        report.update(json.loads(sql("""SELECT json_build_object('p95_scheduling_ms',
          round((1000*percentile_cont(.95) within group(order by extract(epoch from m.claimed_at-m.scheduled_at)))::numeric,2),
          'worker_processes',count(distinct m.worker_id))
          FROM monitor_runs m JOIN resources r ON m.resource_id=r.id WHERE r.status='ACTIVE';""")))
    for _ in range(5):
        plan=json.loads(sql("""EXPLAIN (ANALYZE,FORMAT JSON) SELECT count(*),avg(latency_ms) FROM monitor_runs
            WHERE organization_id=(SELECT organization_id FROM monitor_jobs WHERE due_at IS NOT NULL LIMIT 1)
            AND observed_at>now()-interval '1 day';"""))
        query.append(plan[0]['Execution Time'])
    report.update(monitors=n,duration_s=round(elapsed,2),completed=done,per_second=round(done/elapsed,2),
        max_waiting=max(backlog),remaining=ready,peak_leases=max(busy),cpu_mean=round(statistics.mean(cpu),1),
        rss_peak_mb=round(max(rss)),pool_active_peak=max(pool,default=None),api_p95_ms=p95(api),
        samples=len(api),aggregate_query_ms=round(statistics.mean(query),3))
    print(json.dumps(report),flush=True)
    if done!=n or report['duplicates'] or report['targets_failed']!=n//10: raise RuntimeError('invalid burst')

if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('jar')
    parser.add_argument('--baseline',action='store_true')
    parser.add_argument('--max',type=int,choices=[100,500,1000],default=100)
    args=parser.parse_args()
    os.umask(0o077)
    if os.getenv('PGHOST') or os.getenv('PGSERVICE') or os.getenv('PGPORT','5432')!='5432':
        raise RuntimeError('requires local default PostgreSQL')
    database='ops_burst_'+uuid.uuid4().hex[:10]
    sp.run(['createdb',database],check=True)
    logs=Path(tempfile.mkdtemp(prefix='ops-burst-'))
    print(database,logs,flush=True)
    processes=[];jwt=secrets.token_hex(48);scrape=secrets.token_hex(32)
    server=ThreadingHTTPServer(('127.0.0.1',0),Fixture)
    threading.Thread(target=server.serve_forever,daemon=True).start()
    try:
        for port in (8211,8212): start(port,args.jar,server.server_port,4)
        token,org=create_actor()
        for n in (100,500,1000):
            if n<=args.max: stage(n,token,org,args.baseline)
    finally:
        for process in processes: process.terminate()
        for process in processes: process.wait(timeout=35)
        server.shutdown()
