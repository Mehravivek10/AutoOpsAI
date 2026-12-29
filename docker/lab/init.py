"""Initialize file secrets once. Keep the directory outside shared or published volumes."""
import base64
from pathlib import Path
import secrets
import os
os.umask(0o077)
root=Path(__file__).parent/'private'
root.mkdir(mode=0o700,exist_ok=True)
if root.is_symlink() or root.stat().st_mode & 0o077:
    raise SystemExit('Private directory must have mode 0700')
for name in ['db','jwt','monitor','scrape']:
    path=root/name
    if not path.exists():
        with path.open('x') as f:
            f.write(base64.b64encode(secrets.token_bytes(32)).decode())
        # Local Compose bind mounts retain file modes. Parent remains accessible to the owner only.
        path.chmod(0o444)
