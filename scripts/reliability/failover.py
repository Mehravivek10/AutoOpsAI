"""Crash only processes spawned here. Requires a free local TCP port and PostgreSQL binaries."""
import os, secrets, signal, subprocess as sp, sys, tempfile, threading, time
from pathlib import Path
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import load

os.umask(0o077)
root=Path(tempfile.mkdtemp(dir='/tmp',prefix='autoops-failure-'))
load.logs=root
load.database='postgres'
load.processes=[]
load.jwt=secrets.token_hex(40)
load.scrape=secrets.token_hex(40)
port=55491
for name in ('PGSERVICE','PGHOSTADDR','PGDATABASE','PGUSER'):
    os.environ.pop(name,None)
os.environ.update(PGHOST=str(root),PGPORT=str(port),DB_PASSWORD=secrets.token_hex(24),DB_USER=os.environ['USER'])
(root/'pw').write_text(os.environ['DB_PASSWORD'])
sp.run(['initdb','--no-locale','--encoding=UTF8','--auth-local=trust','--auth-host=scram-sha-256',
        '--pwfile',root/'pw','-D',root/'cluster'],stdout=sp.DEVNULL,check=True)
def postgres(start):
    args=['pg_ctl','-D',root/'cluster','-w']
    args+=['-l',root/'postgres.log','-o',f'-k {root} -h 127.0.0.1 -p {port}','start'] if start else ['-m','fast','stop']
    sp.run(args,check=True,stdout=sp.DEVNULL)

class Controlled(BaseHTTPRequestHandler):
    def do_HEAD(self):
        seen.set()
        release.wait(6)
        self.send_response(503)
        self.end_headers()
        sent.set()
    def log_message(self,*args): pass

def worker(p):
    load.start(p,sys.argv[1],server.server_port,1)
    return load.processes[-1]

def wait_for(predicate,seconds=45):
    start=time.monotonic()
    while time.monotonic()-start<seconds:
        if predicate(): return round(time.monotonic()-start,2)
        time.sleep(.2)
    raise RuntimeError('drill timed out')

def enqueue(name):
    seen.clear(); sent.clear(); release.clear()
    return load.sql(f"""INSERT INTO resources(user_id,resource_name,resource_type,resource_url,status,monitoring_frequency)
                    VALUES (1,'{name}','WEBSITE','http://fixture.autoops.test/fail','ACTIVE',3600) RETURNING id;""")

def verify(rid):
    elapsed=wait_for(lambda:load.sql(f"SELECT count(*) FROM monitor_runs WHERE resource_id='{rid}'")=='1')
    counts=load.sql(f"""SELECT (SELECT count(*) FROM monitor_runs WHERE resource_id='{rid}'),
         (SELECT count(*) FROM monitor_incidents WHERE resource_id='{rid}'),
         (SELECT count(*) FROM incident_events e JOIN monitor_incidents i ON e.incident_id=i.id WHERE i.resource_id='{rid}')""")
    if counts!='1|1|1': raise RuntimeError(counts)
    return elapsed

def kill(p):
    p.kill()
    p.wait(timeout=10)

seen=threading.Event()
sent=threading.Event()
release=threading.Event()
server=ThreadingHTTPServer(('127.0.0.1',0),Controlled)
threading.Thread(target=server.serve_forever,daemon=True).start()
print(root,flush=True)
postgres(True)
locker=None
try:
    proc=worker(8211)
    load.create_actor()
    kill(proc)
    rid=enqueue('before')
    release.set()
    proc=worker(8211)
    print('before claim, full restart',verify(rid),flush=True)
    for case in ['claimed','executed','stalled']:
        rid=enqueue(case)
        wait_for(seen.is_set,10)
        if case=='executed':
            # Hold the resource row after the HTTP request arrives. The result transaction must wait.
            locker=sp.Popen(['psql','-XAtq','-d','postgres'],stdin=sp.PIPE,stdout=sp.PIPE,text=True)
            locker.stdin.write(f"BEGIN; SELECT id FROM resources WHERE id='{rid}' FOR UPDATE;\n")
            locker.stdin.flush()
            if locker.stdout.readline().strip()!=rid: raise RuntimeError('row not locked')
            release.set()
            wait_for(sent.is_set,5)
            wait_for(lambda:load.sql("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type='Lock' AND query LIKE 'SELECT id FROM resources%'")!='0',6)
        if case=='stalled': proc.send_signal(signal.SIGSTOP)
        else: kill(proc)
        if locker:
            locker.stdin.close()
            locker.wait()
            locker=None
        release.set()
        start=time.monotonic()
        survivor=worker(8212)
        if case=='stalled':
            wait_for(lambda:load.sql("SELECT count(*) FROM monitor_workers WHERE stopped_at IS NULL AND heartbeat_at<now()-interval '15 seconds' AND id=(SELECT worker_id FROM monitor_jobs WHERE resource_id='"+rid+"')")=='1',20)
        verify(rid)
        if case=='stalled':
            proc.send_signal(signal.SIGCONT)
            time.sleep(2)
            verify(rid)
            proc.terminate()
            proc.wait(timeout=35)
        print(case,'recovered_s',round(time.monotonic()-start,2),'one run, incident and opening event',flush=True)
        survivor.terminate()
        survivor.wait(timeout=35)
        proc=worker(8211)
    postgres(False)
    time.sleep(9)
    postgres(True)
    rid=enqueue('database')
    release.set()
    print('after database restart',verify(rid),flush=True)
    proc.terminate()
    proc.wait(timeout=35)
    print('graceful stop, outstanding leases',load.sql('SELECT count(*) FROM monitor_jobs WHERE lease_id IS NOT NULL'),flush=True)
finally:
    release.set()
    if locker and locker.poll() is None: locker.terminate()
    for p in load.processes:
        if p.poll() is None: kill(p)
    server.shutdown()
    if (root/'cluster/postmaster.pid').exists(): postgres(False)
