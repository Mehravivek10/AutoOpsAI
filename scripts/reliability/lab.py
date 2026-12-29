"""Smoke-test the dedicated development lab or print a private live metrics dashboard."""
import base64, hashlib, json, os, secrets, subprocess, sys, time
from pathlib import Path
from urllib import request, parse, error

ROOT=Path(__file__).resolve().parents[2]
compose=['docker','compose','-p','opsphase2b','-f',str(ROOT/'docker/compose.lab.yml')]
base='http://127.0.0.1:'+str(int(os.environ.get('LAB_PORT','5210')))
def execute(service,*args,body=None):
    return subprocess.check_output(compose+['exec','-T',service,*args],input=body,text=True)

def api(path,body=None,token='',expected=200):
    req=request.Request(base+path,None if body is None else json.dumps(body).encode(),
        {'Content-Type':'application/json','X-AutoOps-Auth':'1','Authorization':'Bearer '+token})
    try:
        with request.urlopen(req,timeout=8) as response:
            if response.status!=expected: raise RuntimeError('unexpected response')
            return json.load(response)
    except error.HTTPError as problem:
        if expected!=problem.code: raise

def query(expr):
    url='http://127.0.0.1:9090/api/v1/query?'+parse.urlencode(dict(query=expr))
    values=json.loads(execute('prometheus','wget','-qO-',url))['data']['result']
    return float(values[0]['value'][1]) if values else None

def dashboard():
    panels={
        'PLATFORM':{'Scrape targets':'sum(up)','Worker processes':'max(autoops_workers_live)',
            'Stale workers':'max(autoops_workers_stale)','Busy lanes':'sum(autoops_worker_busy)',
            'Due jobs':'max(autoops_jobs_pending)','Expired leases':'max(autoops_jobs_expired)',
            'Oldest lag (s)':'max(autoops_jobs_lag_seconds)','Database reachable':'min(autoops_database_reachable)',
            'Active DB connections':'sum(hikaricp_connections_active)',
            'HTTP p95 (s, 5m)':'histogram_quantile(0.95,sum by (le)(rate(http_server_requests_seconds_bucket[5m])))',
            'Worker errors':'sum(autoops_check_errors_total)','Inconclusive checks':'sum(autoops_check_infra_total)',
            'Rejected results':'sum(autoops_check_rejected_total)','Incident write errors':'sum(autoops_check_incident_errors_total)'},
        'MONITORED TARGETS':{'Passing checks':'sum(autoops_check_pass_total)','HTTP failures':'sum(autoops_check_fail_total)',
            'Incidents opened':'sum(autoops_check_opened_total)'}}
    print('AutoOpsAI • private lab •',time.ctime())
    for panel,items in panels.items():
        print('\n'+panel)
        for label,expr in items.items():
            value=query(expr)
            print(f"{label:<30} {round(value,4) if value is not None else 'no samples'}")

def smoke():
    if 'html' not in request.urlopen(base,timeout=5).read().decode().lower(): raise RuntimeError('frontend')
    if query('sum(up{job="autoops"})')!=3: raise RuntimeError('expected three scrape targets')
    if query('max(autoops_workers_live)')!=2: raise RuntimeError('worker heartbeats')
    for svc in ['backend','worker-a','worker-b']:
        execute(svc,'sh','-ec','wget -S -O /dev/null http://127.0.0.1:8080/actuator/prometheus 2>&1 | grep -q 401')
    name='lab-'+secrets.token_hex(5)
    password=secrets.token_hex(18)+'Aa!'
    code=secrets.token_hex(32)
    digest=base64.urlsafe_b64encode(hashlib.sha256(code.encode()).digest()).decode().rstrip('=')
    execute('postgres','psql','-U','autoops','-d','autoops','-v','ON_ERROR_STOP=1',
            body=f"INSERT INTO beta_invitations(token_digest,username,expires_at) VALUES ('{digest}','{name}',now()+interval '5 minutes');")
    token=api('/api/auth/register',dict(username=name,password=password,invitationCode=code))['accessToken']
    org='/api/v1/organizations/'+api('/api/v1/organizations',token=token)['data'][0]['id']
    def add(path,**data): return api(org+path,data,token)['data']
    project=add('/projects',name='Platform')
    env=add(f'/projects/{project}/environments',name='Lab')
    service=add(f'/environments/{env}/services',name='Fixture',type='REST_API',team='SRE',criticality='HIGH')
    endpoint=f'/services/{service}/monitors'
    for url in ['http://postgres/','http://127.0.0.1/','http://169.254.169.254/','http://[::1]/','http://backend:8080/','http://prometheus/']:
        api(org+endpoint,dict(name='Blocked',type='API',url=url,interval=60),token,400)
    add(endpoint,name='Weather',type='API',url='http://fixture.autoops.test/weather',interval=60)
    for _ in range(30):
        data=api(org+'/overview',token=token)['data']
        if data['stats']['checks']==1 and data['stats']['availability']==100: break
        time.sleep(1)
    else: raise RuntimeError('missing healthy run')
    if os.getenv('LAB_LOGIN_FILE'):
        with os.fdopen(os.open(os.environ['LAB_LOGIN_FILE'],os.O_WRONLY|os.O_EXCL|os.O_CREAT,0o600),'w') as f:
            f.write(f'{base}/login\nUsername: {name}\nPassword: {password}\n')
    print('PASS frontend, monitoring, authorization, destination checks, worker heartbeats and three protected scrapes')

if __name__=='__main__':
    if sys.argv[1:]==['smoke']: smoke()
    elif sys.argv[1:]==['dashboard']: dashboard()
    else: raise SystemExit('use smoke or dashboard')
