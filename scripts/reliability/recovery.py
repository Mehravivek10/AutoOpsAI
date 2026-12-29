"""PostgreSQL archive and restore drill. Credentials come from libpq, never CLI URLs."""
import argparse
from datetime import datetime, timezone
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess as sp
import time
import uuid

def require(condition, reason):
    if not condition:
        raise SystemExit(reason)

def digest(stream):
    h=hashlib.sha256()
    for chunk in iter(lambda:stream.read(1024*1024),b''):
        h.update(chunk)
    return h.hexdigest()

def sql(db,query):
    return sp.check_output(['psql','-XAtq','-v','ON_ERROR_STOP=1','-d',db,'-c',query],text=True).strip()

def manifest(db,snapshot=None):
    prefix="SET TIME ZONE 'UTC'; "
    if snapshot:
        require(re.fullmatch('[0-9A-F-]+',snapshot),'bad snapshot')
        prefix=f"BEGIN ISOLATION LEVEL REPEATABLE READ; SET TRANSACTION SNAPSHOT '{snapshot}'; "+prefix
    tables=sql(db,prefix+"SELECT tablename FROM pg_tables WHERE schemaname='public' ORDER BY 1").splitlines()
    require('flyway_schema_history' in tables and 'resources' in tables,'unexpected schema')
    result={}
    for table in tables:
        require(re.fullmatch('[a-z0-9_]+',table),'unexpected table')
        query=prefix+f'SELECT row_to_json(t)::text AS value FROM public."{table}" t ORDER BY row_to_json(t)::text COLLATE "C"'
        with sp.Popen(['psql','-XAtq','-v','ON_ERROR_STOP=1','-d',db,'-c',query],stdout=sp.PIPE) as proc:
            h=hashlib.sha256()
            count=0
            for line in proc.stdout:
                h.update(line)
                count+=1
            require(proc.wait()==0,'fingerprinting failed')
            result[table]=[count,h.hexdigest()]
    return result

def verify(folder):
    meta=json.loads((folder/'manifest.json').read_text())
    with (folder/'data.dump').open('rb') as f:
        require(meta['sha256']==digest(f),'archive checksum mismatch')
    sp.run(['pg_restore','--list',folder/'data.dump'],stdout=sp.DEVNULL,check=True)
    return meta

def backup(db,root,keep):
    require(re.fullmatch('[a-zA-Z_][a-zA-Z0-9_]*',db),'use a database name')
    require(keep>=1,'keep at least one archive')
    root.mkdir(mode=0o700,parents=True,exist_ok=True)
    require(not root.is_symlink() and root.stat().st_uid==os.getuid() and not root.stat().st_mode & 0o077,
            'use a private directory (0700)')
    name=db+'-'+datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%S')+'-'+uuid.uuid4().hex[:8]
    folder=root/('.partial-'+name)
    folder.mkdir()
    with sp.Popen(['psql','-XAtq','-v','ON_ERROR_STOP=1','-d',db],text=True,stdin=sp.PIPE,stdout=sp.PIPE) as proc:
        proc.stdin.write("BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY; SELECT pg_export_snapshot(),extract(epoch FROM now());\n")
        proc.stdin.flush()
        snapshot,at=proc.stdout.readline().strip().split('|')
        sp.run(['pg_dump','--snapshot',snapshot,'-Fc','--no-owner','--no-acl','-d',db,'-f',folder/'data.dump'],check=True)
        tables=manifest(db,snapshot)
        proc.stdin.close()
    with (folder/'data.dump').open('rb') as f:
        meta=dict(sha256=digest(f),tables=tables,snapshot_epoch=float(at))
    (folder/'manifest.json').write_text(json.dumps(meta))
    verify(folder)
    folder.rename(root/name)
    # Retire complete archives into a separate directory for explicit operator disposal.
    archives=sorted((d for d in root.glob(db+'-*') if re.fullmatch(db+r'-\d{8}T\d{6}-[a-f0-9]{8}',d.name)
                     and d.is_dir() and not d.is_symlink()),key=lambda d:d.stat().st_mtime_ns,reverse=True)
    for old in archives[keep:]:
        (root/'retired').mkdir(exist_ok=True)
        old.rename(root/'retired'/old.name)
    print(root/name)

def restore(folder):
    start=time.monotonic()
    meta=verify(folder)
    target='dr_'+uuid.uuid4().hex
    sp.run(['createdb','-T','template0',target],check=True)
    sp.run(['pg_restore','--no-owner','--no-acl','--single-transaction','--exit-on-error','-d',target,folder/'data.dump'],check=True)
    require(manifest(target)==meta['tables'],'restored tables differ')
    require(sql(target,'SELECT count(*) FROM flyway_schema_history WHERE NOT success')=='0','failed migration')
    print(json.dumps(dict(target=target,verified_tables=len(meta['tables']),restore_seconds=round(time.monotonic()-start,3),
                          snapshot_age_at_start_s=round(time.time()-meta['snapshot_epoch']-(time.monotonic()-start),3))))

if __name__=='__main__':
    os.umask(0o077)
    p=argparse.ArgumentParser()
    sub=p.add_subparsers(dest='action',required=True)
    b=sub.add_parser('backup')
    b.add_argument('database')
    b.add_argument('directory',type=Path)
    b.add_argument('--keep',type=int,default=7)
    for action in ['verify','restore']:
        sub.add_parser(action).add_argument('directory',type=Path)
    args=p.parse_args()
    if args.action=='backup': backup(args.database,args.directory,args.keep)
    elif args.action=='verify': verify(args.directory); print('Verified archive digest and contents index')
    else: restore(args.directory)
