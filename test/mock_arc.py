"""ARC Control on the mock NAS and the project's pages on GitHub. Shapes are taken from the package's own scripts (5.1.41)."""
import json, io, zipfile, time, threading
from http.server import *
from urllib.parse import *
import mock_dsm as M
A={"on":True,"admin":True,"log":[],"loader":"5.0.9","pkg":"5.1.30-0","job":{"success":True,"status":"idle","step":"","percent":0,"message":""},"tick":0,"html":False}
ADD=[dict(name=n,description=d,version="1."+str(i),category=c,installed=o) for i,(n,d,c,o) in enumerate([("hdddb","Adds unlisted drives to the DSM drive database","Storage",True),("cpufreqscaling","CPU frequency scaling governor","System",True),("sensors","Hardware sensors and fan control","System",True),("arcdns","Dynamic DNS for Arc","Network",False),("nvmecache","NVMe volume and cache support","Storage",False)])]
SNAP=[dict(name="20261224-180000-arc.yml",loader="arc",format="yml",time=int(time.time())-20000,size=2300,reason="Before Addons change (enable hdddb)")]
CPU=dict(gov="schedutil",turbo=True,epp=128); PERM=[dict(id=1,package="ContainerManager",version="24",description="Docker",enabled=False),dict(id=2,package="PlexMediaServer",version="1.4",description="Plex",enabled=True)]; USERS=[dict(id=1,name="anna",uid=1026,gid=100,enabled=False)]
RULES=dict(DSM_NOTIFY=1,LOADER_NOTIFY=0,RULE_UPDATE=1,RULE_BOOT=1,RULE_SMART=0,RULE_SMART_TREND=1,RULE_STORAGE=0,RULE_CPU_TEMP=0,CPU_TEMP_LIMIT=80,CPU_TEMP_MINUTES=5,RULE_DISK_TEMP=0,DISK_TEMP_LIMIT=60,NVME_TEMP_LIMIT=60,DISK_TEMP_MINUTES=10,RULE_FAN=0,RULE_MEMORY=0,MEMORY_LIMIT=90,MEMORY_MINUTES=15)
AU=dict(enabled=False,time="04:00",auto={}); ACK=[False]
FAN={"fullfan":dict(minTemp=20,minPwm=50,midTemp=50,midPwm=180,maxTemp=70,maxPwm=255),"coolfan":dict(minTemp=30,minPwm=40,midTemp=55,midPwm=120,maxTemp=75,maxPwm=255),"quietfan":dict(minTemp=40,minPwm=30,midTemp=60,midPwm=90,maxTemp=80,maxPwm=255)}; FM=["coolfan"]
def cgi(name,q,post,body):
    a=q.get("action",""); ok=lambda **k:dict(success=True,**k); B=lambda:json.loads(body or "{}"); A["log"].append((name,dict(q),post,body))
    need=lambda:None if post else (_ for _ in ()).throw(AssertionError("POST wanted: "+name+str(q)))
    if name=="getArcReleaseInfo": return ok(installed=A["loader"],status="update available",tag="5.0.16",notes="",url="",updateAllUrl="",message="")
    if name=="getSysStatic": return dict(result=dict(dsmInfo=[dict(model="SA6400",version="7.2.2",build="72806",sn="SECRET",hostname="nas")],loaderInfo=[dict(llabel=A.get("label","Arc"),lversion=A["loader"],lbuild="26.12.01",laccesstoken="TOKENSECRET")],packageInfo=[dict(name="arc-control",displayname="Arc Control",version=A["pkg"],description="")],cpuInfo=[dict(cpu="Hardware",model="Intel(R) Core(TM) i5-14400",sockets=1,cores="10",threads="16",governor="schedutil",driver="acpi-cpufreq",vm=False,hwp=True,cppc=False,maxClockMhz=4700,board="ASRock",kernel="5.10.55",memory="64 GB")],iGPUInfo=[],storageControllers=[],nvmeDisks=[],networkInfo=[]))
    if name=="loaderUpdate":
        if a in("update","rebuild","both"): need(); A["job"]=dict(success=True,status="running",step="download",percent=5,message="Downloading",job=a,tag=q.get("tag","")); A["tick"]=0; return ok(started=True,job=a)
        if a=="status":
            if A["job"]["status"]=="running": A["tick"]+=1; A["job"].update(percent=min(100,A["tick"]*35),message="Building the ramdisk"); 
            if A["tick"]>=2 and A.get("bad"): A["job"].update(status="error",error="No space left on the loader disk")
            if A["tick"]>=3 and A["job"]["status"]=="running": A["job"].update(status="success",percent=100,message="Done. Reboot to finish.")
            return A["job"]
        if a=="log": return "line 1\n\x1b[32mline 2 built\x1b[0m\n 10%\r 99%\r\n"+"".join("+ step %d\n"%i for i in range(A["tick"]*30))+("ERROR: no space\n" if A.get("bad") else "")
        if a=="dismiss": need(); A["job"]=dict(success=True,status="idle",step="",percent=0,message=""); return ok()
        if a=="targets": return ok(stable="5.0.16",beta="5.1.0b2")
        if a=="rollback-status": return ok(loader="arc",supported=True,auto="3",deps=[dict(name="modules",version="26.12")],rollback=dict(kept=True,version="5.0.8"))
        if a=="rollback-auto": need(); assert q["value"] in "0235"; return ok()
        if a=="rollback-go": need(); return ok()
    if name=="loaderReboot": need(); assert q["mode"] in("config","recovery","junior","automated","update","uefi","dsm"); return ok()
    if name=="getAddons": return ok(result=dict(addons=ADD))
    if name=="updateAddons": need(); b=B(); [x.update(installed=b["action"]=="enable") for x in ADD if x["name"]==b["name"]]; return ok(message="ok")
    if name=="governor":
        if a=="set": need(); CPU["gov"]=q["value"]
        return ok(current=CPU["gov"],available=["schedutil","performance","powersave"],config="schedutil",persisted=False,hwp_active=False,min_freq=800000,max_freq=4700000,cur_freq=2100000)
    if name=="turbomode":
        if a=="set": need(); CPU["turbo"]=q["value"]=="on"
        return ok(available=True,driver="acpi-cpufreq",enabled=CPU["turbo"],persisted=not CPU["turbo"])
    if name=="epp":
        if a=="set": need(); CPU["epp"]={"performance":0,"balance_performance":128,"balance_powersave":192,"powersave":255}[q["value"]]
        return ok(available=True,value=CPU["epp"],name="balance_performance",persisted=False,vm=False,kind="hwp",hwp_switch=False,hwp_setting="on",hwp_active=True)
    if name in("clocklimit","cores","ecores","schedutil"): return dict(success=False,error="not available")
    if name=="getFanCurves": return ok(curve={},table=FAN,fans=[dict(channel="hwmon2/fan1",key="hwmon2_fan1",rpm=920,excluded=False,sensor="cpu",table=None)],fanMode=FM[0],sensors=[],cpuSensor=dict(temp=47),disks=[],disksAge=20,sensorAssign=True,usingDefaults=False,fanExclude=[])
    if name=="setFanCurves": need(); b=B(); FM[0]=b.get("fanMode",FM[0]); FAN.update({k:b["table"][k] for k in FAN}); return ok(message="saved")
    if name=="health":
        if a=="ack": need(); ACK[0]=True; return ok(ack={"temps":"warn"})
        if a=="unack": need(); ACK[0]=False; return ok(ack={})
        t=dict(id="temps",tone="ok" if ACK[0] else "warn",label="Temperatures",value="Drive 3 at 56 C",tab="disks",**(dict(acked=True,ackTone="warn") if ACK[0] else {})); return ok(enabled=True,items=[dict(id="storage",tone="ok",label="Storage",value="3 volumes, no errors",tab="storage"),t],ack={},worst=None,counts=dict(bad=0,warn=1),version="5.1.30",spark={},diskTemp=dict(min=33,max=56),fan=920)
    if name=="storageHealth":
        if a=="diag": return ok(filesystems=[dict(mount="/volume1",fs="btrfs",md="md2",size=4000787030016,used=2000787030016,stats=dict(write_io_errs=0,corruption_errs=0),unusedOnly=False,scrub=dict(running=False)),dict(mount="/volume2",fs="ext4",md="md3",size=4000787030016,used=1000787030016,ext4=dict(errors=2))],raids=[dict(md="md2",level="raid5",members=["sata1","sata2"],total=3,active=3,map="UUU",action="idle")],kernel=[dict(device="sata3",count=4,message="ata3: hard resetting link",boot=False)],uptime=99999)
        need(); return ok()
    if name=="backup":
        if a=="list": return ok(image=None,imageInfo=dict(sourceBytes=2e9,volume="/volume1",free=9e11,format="gzip"),loader="arc",configName="user-config.yml",configFormat="yml",configFound=True,auto=True,keep=10,snapshots=SNAP,machineKey=dict(present=True,last=0),dss=[dict(src="own",name="nas_1.dss",size=900000,time=int(time.time())-90000)])
        if a=="download": return "arc:\n  a: 1\n"
        need()
        if a=="snapshot": SNAP.insert(0,dict(name="20261225-010000-arc.yml",loader="arc",format="yml",time=int(time.time()),size=2300,reason="Taken by hand"))
        if a=="delete": SNAP[:]=[x for x in SNAP if x["name"]!=q["name"]]
        return ok()
    if name=="permissions":
        if a=="list-packages": return ok(result=PERM,total=2)
        if a=="list-users": return ok(result=USERS,total=1)
        if a=="status": return ok()
        need(); b=B()
        if a=="update-package": [x.update(enabled=b["enabled"]) for x in PERM if x["package"]==b["package"]]
        if a=="update-user": [x.update(enabled=b["enabled"]) for x in USERS if x["name"]==b["name"]]
        return ok(message="")
    if name=="autoUpdate":
        if a=="save": need(); AU.update(B())
        return ok(settings=AU,running=False,checked=int(time.time()),error="",installing="",packages=[dict(package="arc-control",dname="Arc Control",installed=A["pkg"],available="5.1.41-0",update=True,compatible=True)])
    if name=="notifications":
        if a=="save": need(); RULES.update(B()["rules"])
        if a=="test": need(); return ok()
        return ok(loader="arc",rules=RULES,loaderRead=True,webhook=dict(enabled=False,url=""),discord=dict(enabled=False,userId="",accessToken="TOKENSECRET"),addon=dict(installed=True,running=True),dsmAvailable=True,recent=[dict(t=int(time.time())-5000,title="Boot",text="DSM started")])
    if name=="appSettings": return ok(health=True)
    if name=="driverCheck": return ok(devices=[],missing=0)
    if name=="getDmesg": return ok(result="[0.0] Linux version 5.10.55")
    if name=="sequentialIO": return ok(caches=[]) if a=="list" else ok(message="set")
    if name=="deduplication": return dict(success=False,error="This system does not support Btrfs Data Deduplication")
    if name=="getSysDiagnostic": return dict(result=dict(cpu=dict(temp=47)))
    if name=="report": return ok(report=None)
    if name=="speedtest": return ok(available=True)
    return dict(success=False,error="Unknown action")
def serve_cgi(s,post,body=""):
    """True when the request was for ARC Control."""
    u=urlsplit(s.path)
    if not u.path.startswith("/webman/3rdparty/arc-control/"): return False
    if not A["on"]: s.send_response(404); s.send_header("Content-Length","0"); s.end_headers(); return True
    f=u.path.split("/")[-1]; q=dict(parse_qsl(u.query,keep_blank_values=True))
    if f=="index.html": s.out(b"<!doctype html><html><head><title>Arc Control</title></head><body></body></html>","text/html"); return True
    sid=(s.headers.get("Cookie") or "").replace("id=","")
    if sid!=M.SID["ok"] or not M.SID["ok"] or s.headers.get("X-SYNO-TOKEN")!="T": s.out(json.dumps(dict(success=False,auth=False,reason="no-session",error="Not signed in")).encode()); return True
    if not A["admin"]: s.out(json.dumps(dict(success=False,auth=False,reason="not-admin",error="No")).encode()); return True
    r=cgi(f[:-4],q,post,body); s.out(r.encode() if isinstance(r,str) else json.dumps(r).encode(),"text/plain" if isinstance(r,str) else "application/json",{"Content-Disposition":"attachment"} if q.get("action")=="download" else {}); return True
g0,p0=M.H.do_GET,M.H.do_POST
def do_GET(s):
    if not serve_cgi(s,False): g0(s)
def do_POST(s):
    if s.path.startswith("/webman/3rdparty/"): return serve_cgi(s,True,s.rfile.read(int(s.headers["Content-Length"])).decode())
    p0(s)
M.H.do_GET=do_GET; M.H.do_POST=do_POST
G={"loader":"5.0.16","api":False,"limit":False,"hits":[]}
DATA='''apollolake:
  "DS1019+":
    "7.4.1-90080-0":
      url: "https://x/7.4.1.pat"
      hash: "a"
epyc7002:
  "SA6400":
    "7.4.1-90080-0":
      url: "https://x"
      hash: "b"
    "7.3.2-86009-4":
      url: "https://x"
    "7.2.2-72806-0":
      url: "https://x"
    "7.2.1-69057-1":
      url: "https://x"
  "SA6400X":
    "9.9.9-1-0":
      url: "https://x"
'''
class Hub(BaseHTTPRequestHandler):
    def log_message(s,*a): pass
    def do_GET(s):
        p=s.path; G["hits"].append(p); T=dict(arc=G["loader"],arx="2.0.17",rr="26.9.0",RRManager="4.0-8",**{"arc-control":"arc-control_x64_5.1.41-0","arc-configs":"26.12.23"})
        def out(c,b=b"",**h):
            s.send_response(c); [s.send_header(k.replace("_","-"),v) for k,v in h.items()]; s.send_header("Content-Length",str(len(b))); s.end_headers(); s.wfile.write(b)
        if p.startswith("/mode/"): G.update(api=p.endswith("api"),limit=p.endswith("limit")); return out(200)
        if G["limit"]: return out(403)
        if p.startswith("/web/") and p.endswith("/releases/latest"): return out(403) if G["api"] else out(302,Location="https://github.com/AuxXxilium/x/releases/tag/"+T[p.split("/")[2]])
        if p=="/api/rr/releases/tags/26.9.0": return out(200,json.dumps(dict(body="1. 修复 p3.\r\n2. 更新 cpuinfo.\r\n\r\n1. Fixed the p3 partition.\r\n2. Updated cpuinfo.\r\n\r\n**Full Changelog**: x")).encode())
        if p=="/raw/rr/26.9.0/docs/models.json": return out(200,json.dumps(dict(epyc7002=dict(productvers={"7.3":"7.3-5.10.55","7.2":"7.2-5.10.55"},models=["SA6400"]))).encode())
        if p=="/raw/rr/main/docs/pats.json": return out(200,json.dumps({"SA6400":{k:dict(url="u",sum="0") for k in ("7.5.0-99999-0","7.3.2-86009-0","7.2.2-72806-0","7.2.1-69057-1","7.2.1-69057-0")},"DS918+":{"7.1.1-42962-1":{}}}).encode())
        if p.startswith("/api/"): return out(200,json.dumps(dict(tag_name=T[p.split("/")[2]])).encode())
        if p.endswith(".zip"):
            b=io.BytesIO(); z=zipfile.ZipFile(b,"w",zipfile.ZIP_DEFLATED); z.writestr("VERSION","26.12.23"); z.writestr("data.yml",DATA); z.close(); return out(200,b.getvalue())
        if p=="/raw/arc/main/CHANGELOG.md": return out(200,"# Changelog\n\n## 5.0.16\n\n- New DSM 7.4.1\n- Fixes\n\n## 5.0.15\n\nold\n".encode())
        if p=="/raw/arc-control/main/CHANGELOG.md": return out(200,"# Notes\n\n## 5.1.41\n\n- Fan page\n\n## 5.1.40\n\nold\n".encode())
        out(404)
def hub(port): threading.Thread(target=ThreadingHTTPServer(("127.0.0.1",port),Hub).serve_forever,daemon=True).start()
TV={"got":[],"err":0,"port":0}
class Tele(BaseHTTPRequestHandler):
    """A TV: gives its description and does what it is told."""
    def log_message(s,*a): pass
    def out(s,c,b): s.send_response(c); s.send_header("Content-Length",str(len(b))); s.end_headers(); s.wfile.write(b)
    def do_GET(s): s.out(200,"""<?xml version="1.0"?><root xmlns="urn:schemas-upnp-org:device-1-0"><device><friendlyName>Телевизор &amp; Ко</friendlyName><serviceList><service><serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType><controlURL>/rc</controlURL></service><service><serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType><controlURL>/av/control</controlURL></service></serviceList></device></root>""".encode())
    def do_POST(s):
        b=s.rfile.read(int(s.headers["Content-Length"])).decode(); a=s.headers["SOAPAction"].strip('"').split("#")[1]; assert s.path=="/av/control"; got=None
        import xml.dom.minidom as X; d=X.parseString(b)
        if a=="Play" and TV["err"]: TV["err"]-=1; return s.out(500,b"<s:Envelope><errorCode>701</errorCode></s:Envelope>")
        if a=="SetAVTransportURI":
            u=d.getElementsByTagName("CurrentURI")[0].firstChild.data; m=X.parseString(d.getElementsByTagName("CurrentURIMetaData")[0].firstChild.data); import urllib.request as R; r=R.Request(u,headers={"Range":"bytes=2-5"}); r=R.build_opener(R.ProxyHandler({})).open(r); got=(u,r.status,r.read(),r.headers["Content-Type"],m.getElementsByTagName("dc:title")[0].firstChild.data)
        TV["got"].append((a,got)); s.out(200,b"<ok/>")
def tele(port,ssdp):
    import socket; threading.Thread(target=ThreadingHTTPServer(("127.0.0.1",port),Tele).serve_forever,daemon=True).start(); k=socket.socket(socket.AF_INET,socket.SOCK_DGRAM); k.bind(("127.0.0.1",ssdp))
    def run():
        while True:
            b,f=k.recvfrom(4096)
            if b"MediaRenderer" in b: k.sendto(b"HTTP/1.1 200 OK\r\nLOCATION: http://127.0.0.1:%d/desc.xml\r\nST: x\r\n\r\n"%port,f); k.sendto(b"HTTP/1.1 200 OK\r\nLocation: http://127.0.0.9:%d/evil.xml\r\n\r\n"%port,f)
    threading.Thread(target=run,daemon=True).start()

CASTGOT=[]
def castv(port,mdns,pem):
    """A TV with Google Cast: takes the file from the address, as a real one."""
    import socket,ssl,struct,urllib.request
    def fld(m):
        i=0; r={}
        def num():
            nonlocal i; v=s=0
            while True:
                x=m[i]; i+=1; v|=(x&127)<<s; s+=7
                if x<128: return v
        while i<len(m):
            t=num()
            if t&7==0: r[t>>3]=num()
            else: l=num(); r[t>>3]=m[i:i+l].decode(); i+=l
        return r
    def msg(a,b,ns,o):
        def f(n,s):
            s=s.encode(); l=len(s); q=bytes([n<<3|2])
            while l>127: q+=bytes([l&127|128]); l>>=7
            return q+bytes([l])+s
        m=b"\x08\x00"+f(2,a)+f(3,b)+f(4,ns)+b"\x28\x00"+f(6,json.dumps(o)); return struct.pack(">I",len(m))+m
    N="urn:x-cast:com.google.cast."
    def talk(k):
        try:
            k.sendall(msg("receiver-0","sender-0",N+"tp.heartbeat",dict(type="PING"))); f=k.makefile("rb"); ap=dict(appId="CC1AD845",transportId="web-7",sessionId="s7")
            while True:
                n=struct.unpack(">I",f.read(4))[0]; r=fld(f.read(n)); assert r[1]==0 and r[5]==0; o=json.loads(r[6]); CASTGOT.append((r[3],o["type"]))
                if o["type"]=="LAUNCH": k.sendall(msg("receiver-0","*",N+"receiver",dict(type="RECEIVER_STATUS",requestId=o["requestId"],status=dict(volume={})))); k.sendall(msg("receiver-0","*",N+"receiver",dict(type="RECEIVER_STATUS",requestId=0,status=dict(applications=[ap]))))
                if o["type"]=="LOAD":
                    assert r[3]=="web-7"; md=o["media"]
                    if md["contentType"].startswith("video/x-odd"): k.sendall(msg("web-7","sender-0",N+"media",dict(type="LOAD_FAILED",requestId=o["requestId"]))); continue
                    b=urllib.request.build_opener(urllib.request.ProxyHandler({})).open(md["contentId"]).read(); CASTGOT.append(("file",b,md["contentType"],md["metadata"]["title"])); k.sendall(msg("web-7","sender-0",N+"media",dict(type="MEDIA_STATUS",requestId=o["requestId"],status=[dict(playerState="PLAYING")])))
                    if b.endswith(b"!"): k.close(); return
        except Exception as e: CASTGOT.append(("end",str(e)[:60]))
    c=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); c.load_cert_chain(pem); q=socket.create_server(("127.0.0.1",port))
    def door():
        while True: a,_=q.accept(); threading.Thread(target=lambda a=a:talk(c.wrap_socket(a,server_side=True)),daemon=True).start()
    threading.Thread(target=door,daemon=True).start(); u=socket.socket(socket.AF_INET,socket.SOCK_DGRAM); u.bind(("127.0.0.1",mdns))
    def ans():
        while True:
            b,f=u.recvfrom(4096)
            if b"\x0b_googlecast\x04_tcp\x05local\x00" in b: fn="fn=Зал".encode(); u.sendto(b[:2]+b"\x84\x00\x00\x00\x00\x01"+b"\x00"*4+b"\x0b_googlecast\x04_tcp\x05local\x00"+bytes([5])+b"id=12"+bytes([len(fn)])+fn+bytes([4])+b"ca=1",f)
    threading.Thread(target=ans,daemon=True).start()
