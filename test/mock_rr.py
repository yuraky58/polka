"""RR Manager on the mock NAS. Shapes are taken from the package's own script (4.0-8). RR_REAL=<folder of the package> puts the real script in its place."""
import json, os, re, subprocess
from urllib.parse import *
import mock_dsm as M
CONF='''kernel: official
lkm: prod
platform: epyc7002
model: SA6400
productver: "7.3"
dt: "true"
sn: SECRETSN
mac1: 00aabbccddee
cmdline: {}
synoinfo:
  maxlanport: "8"
addons:
  acpid: ""
  beep: "-m 3"
  mountloader: ""
  "powersched": ""
modules:
  "RRORG": ""
  8139cp: ""
  r8125: ""
'''
R={"on":True,"open":True,"conf":CONF,"ver":"26.7.4","pkg":"4.0-7","state":"idle","msg":"Ready.","run":0,"bad":False,"cut":False,"busy":False,"mount":"ready","pend":False,"log":"","calls":[],"lose":False,"cpu":"Intel(R) Core(TM) i5-14400"}
ADDS=[("acpid","ACPI daemon",False),("beep","Beep when starting",False),("disks","Adjust disks",True),("hdddb","Drive database",False),("mountloader","Mounts the loader disk",False),("powersched","Power schedule",False),("reboottoloader","Restart to RR",False)]
MODS=[("8139cp","RealTek 8139C+"),("r8125","Realtek 2.5G"),("igc","Intel 2.5G"),("nvme","NVMe")]
def has(sec,name): return bool(re.search(r'(?ms)^%s:.*?^\s+"?%s"?:'%(sec,re.escape(name)),R["conf"])) and name in [l.strip().split(":")[0].strip('"') for l in R["conf"].split(sec+":")[1].split("\n")[1:] if l.startswith(" ")]
def tick():
    if R["run"]:
        R["run"]-=1
        if R["run"]==2: R.update(msg="Applying updateall.zip."); R["log"]+="[x] Applying\n"
        if R["run"]==0:
            if R["bad"]: R.update(state="failed",msg="RR update failed. Check the log section for details."); R["log"]+="Checksum validation failed.\n"
            elif R["cut"]: R.update(state="running")
            elif R["self"]: R.update(state="idle",pkg="4.0-8")
            else: R.update(state="pending-reboot",ver="26.9.0",pend=True,msg="RR update completed. Reboot DSM when you are ready.")
def cgi(a,q):
    R["calls"].append((a,dict(q))); ok=lambda **k:(200,dict(ok=True,**k)); busy=(200,dict(ok=True,busy=True,retry=True,message="RR Manager is busy with another task."))
    if a=="overview":
        tick(); run=R["run"]>0; return ok(busy=run,currentVersion=R["ver"],currentPackageVersion=R["pkg"],updateState="pending-reboot" if R["pend"] else R["state"],updateMessage=R["msg"],updateRunning=run,hardware=dict(cpuModel=R["cpu"],firmwareMode="UEFI",pciDevices=[],usbDevices=[]),boot=dict(lockState="idle",mountStatus="busy" if run else R["mount"],mountMessage="Ready." if R["mount"]=="ready" else "Boot device /dev/synoboot is not available.",accessMethod="rrmdo",bootType="DT",model="SA6400",version="7.3",kernel="official",lkm="prod",mev="unknown",sn="SECRETSN",mac1="00aabbccddee",mac2="unknown"))
    if R["busy"]: return busy if a!="modules" else (409,dict(ok=False,error="RR Manager is busy with another task."))
    if a=="read": return ok(file="user-config",label="user-config.yml",path="/mnt/p1/user-config.yml",content=R["conf"].rstrip("\n"))
    if a=="write":
        if not R["lose"]: R["conf"]=q["content"]; R["pend"]=True
        return ok(message="saved")
    if a=="addons": return ok(items=[dict(name=n,system="true" if s else "false",description=d,installed=has("addons",n)) for n,d,s in ADDS])
    if a=="modules": return ok(items=[dict(name=n,description=d,installed=has("modules",n)) for n,d in MODS])
    if a=="log": return ok(log=R["log"])
    if a in("start-rr-update-online","start-rrm-update-online"):
        if R["run"]: return 409,dict(ok=False,error="An RR update is already running.")
        R.update(run=4,self="rrm" in a,state="running",msg="Downloading updateall-26.9.0.zip from GitHub.",log="[x] Starting\n"); return ok(message="Online update started.",latestVersion="4.0-8" if R["self"] else "26.9.0",assetName="x.zip")
    return 400,dict(ok=False,error="Unsupported action.")
def real(s,post,body):
    u=urlsplit(s.path); e=dict(os.environ,REQUEST_METHOD="POST" if post else "GET",QUERY_STRING=u.query,CONTENT_LENGTH=str(len(body)),PKG_ROOT=os.environ["RR_REAL"],MOUNT_BASE=os.environ["RR_REAL"]+"/mnt",RRM_SKIP_MOUNT="1")
    o=subprocess.run(["bash",os.environ["RR_REAL"]+"/app/scripts/api.cgi"],input=body,capture_output=True,env=e).stdout; h,_,b=o.partition(b"\n\n"); c=int(re.search(rb"Status: (\d+)",h).group(1)); return c,b
def serve(s,post):
    u=urlsplit(s.path)
    if not u.path.startswith("/webman/3rdparty/rr-manager/"): return False
    body=s.rfile.read(int(s.headers.get("Content-Length") or 0)) if post else b""; q=dict(parse_qsl(u.query,keep_blank_values=True)); q.update(parse_qsl(body.decode(),keep_blank_values=True)); a=q.pop("action","")
    def out(c,b): s.send_response(c); s.send_header("Content-Type","application/json"); s.send_header("Content-Length",str(len(b))); s.end_headers(); s.wfile.write(b)
    if not R["on"]: out(404,b""); return True
    if (s.headers.get("Cookie") or "").replace("id=","")!=M.SID["ok"] and not R["open"]: out(200,b"<html>login</html>"); return True
    if os.environ.get("RR_REAL"): out(*real(s,post,body)); return True
    c,o=cgi(a,q); out(c,json.dumps(o,ensure_ascii=False).encode()); return True
g0,p0=M.H.do_GET,M.H.do_POST
def do_GET(s):
    if not serve(s,False): g0(s)
def do_POST(s):
    if not serve(s,True): p0(s)
M.H.do_GET=do_GET; M.H.do_POST=do_POST
