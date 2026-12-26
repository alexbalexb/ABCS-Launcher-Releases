"""Rebuild unsigned ABCS aRDP 6.5.0-28 from the original free ARM64 release."""
import hashlib,sys,subprocess as sp
from pathlib import Path
root=Path(__file__).resolve().parent
apk,tool,out=map(lambda x:Path(x).resolve(),sys.argv[1:])
for f,h in [(apk,"19f8c4294364ef4cbf5f6246f4b57fecad09397647869ba0fd2e65564d186f34"),(tool,"66cf4524a4a45a7f56567d08b2c9b6ec237bcdd78cee69fd4a59c8a0243aeafa")]:
    if hashlib.sha256(f.read_bytes()).hexdigest()!=h:raise ValueError(f.name)
out.mkdir(parents=True,exist_ok=False)
cmd=["java","-jar",tool]
sp.run(cmd+["d","-p",out/"framework","-o",out/"project",apk],check=True)
sp.run(["git","apply","--whitespace=nowarn","-p2",root/"changes.patch"],cwd=out/"project",check=True)
sp.run(cmd+["b","-p",out/"framework",out/"project","-o",out/"unsigned.apk"],check=True)
