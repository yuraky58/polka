"""Minimal stand-in for DSM File Station, strict about the parameter formats in Synology's API guide."""
import json, ssl, sys, time, re, io, threading
from http.server import *
from urllib.parse import *
from email.parser import BytesParser
FWV=["DSM 7.2.2-72806"]; NEXT=[None]; LINKS=[dict(id="aB3",url="https://192.168.1.10:5001/sharing/aB3",path="/Документы/План электрики.pdf",name="План электрики.pdf",isFolder=False,has_password=True,date_expired="2027-01-05 00:00:00",status="valid"),dict(id="old",url="https://x/sharing/old",path="/x",name="x",isFolder=True,has_password=False,date_expired="0",status="expired")]; SZ={}
GB=2**30; now=time.time(); D=86400
FS={}; DATA={}; SID={"n":0,"ok":None,"moved":None}; LOG=[]; PING=["0123"]; CUT=[0]; LOGINS=[]; ASLEEP=[False]
def add(p,d=False,size=0,age=0): FS[p]=dict(isdir=d,size=size,mtime=int(now-age*D))
def seed():
    FS.clear()
    [add(p,True) for p in ("/home/Photos","/home/Photos/PhotoLibrary","/home/Photos/Поездки")]
    for s,a in [("/homes",30),("/Документы",0.1),("/Фото",2),("/Видео",12),("/backup",1)]: add(s,True,0,a)
    b="/Документы"
    for n,a in [("Квартира",3),("Дача",40),("Договоры",9),("Налоги 2025",200)]: add(f"{b}/{n}",True,0,a)
    for n,z,a in [("Смета на ремонт.xlsx",184320,0.05),("Смета поездки.docx",48211,0.2),("Скан страховки.pdf",8.4e6,1),("План электрики.pdf",2.1e6,3),("IMG_2041.jpg",4.2e6,3.2),("Инструкция к плите.pdf",1.3e6,29),("Архив писем.zip",312e6,64),("Список дисков.csv",2210,5),("Прогулка у озера.mp4",1.7e9,31),("заметки.txt",900,120),("Файл 10.txt",10,2),("Файл 2.txt",10,2),("<img src=x onerror=alert(1)>.txt",5,400)]: add(f"{b}/{n}",False,int(z),a)
    for i in range(1500): add(f"/backup/log-{i}.txt",False,i*1000,i/9)
    for i in range(18): add(f"/Фото/DSC_{1000+i}.jpg",False,int(3e6+i*2e5),i*2)
seed()
class H(BaseHTTPRequestHandler):
    protocol_version="HTTP/1.1"
    def log_message(s,*a): pass
    def out(s,b,t="application/json; charset=utf-8",h={}):
        s.send_response(200); s.send_header("Content-Type",t); s.send_header("Content-Length",str(len(b)))
        for k in h: s.send_header(k,h[k])
        s.end_headers(); s.wfile.write(b)
    def ok(s,d=None): s.out(json.dumps({"success":True,"data":d or {}}).encode())
    def er(s,c): s.out(json.dumps({"success":False,"error":{"code":c}}).encode())
    def do_GET(s): s.go(dict(parse_qsl(urlsplit(s.path).query,keep_blank_values=True)))
    def do_POST(s):
        q=dict(parse_qsl(urlsplit(s.path).query)); b=s.rfile.read(int(s.headers["Content-Length"])); ct=s.headers["Content-Type"]
        if ct.startswith("multipart"):
            m=BytesParser().parsebytes(b"Content-Type: "+ct.encode()+b"\r\n\r\n"+b)
            parts=m.get_payload()
            if q.get("api")=="SYNO.Core.Certificate":
                CERTIN.clear(); CERTIN.update({x.get_param("name",header="content-disposition"):x.get_payload(decode=True) for x in parts}); return s.ok() if q["method"]=="import" and q["_sid"]==SID["ok"] else s.er(119)
            if q.get('api','').startswith(('SYNO.NoteStation','SYNO.DownloadStation')) or any(x.get_param('name',header='content-disposition')=='api' and b'DownloadStation' in x.get_payload(decode=True) for x in parts):
                for x in parts:
                    z=x.get_param('name',header='content-disposition')
                    if x.get_filename(): q['_files']=(z,x.get_payload(decode=True))
                    else: q[z]=x.get_payload(decode=True).decode()
                return s.go(q)
            assert parts[-1].get_param("name",header="content-disposition")=="file"
            for x in parts[:-1]: q[x.get_param("name",header="content-disposition")]=x.get_payload(decode=True).decode()
            raw=re.search(rb'name="file"; filename="([^"]*)"',b).group(1).decode(); q["_f"]=(raw,parts[-1].get_payload(decode=True))
        else: q.update(parse_qsl(b.decode(),keep_blank_values=True))
        s.go(q)
    def who(s): return "phone" if (s.headers.get("Host") or "").startswith("127.") else "router" # through the outside address a router stands in between
    def go(s,q):
        if s.path.startswith("/ss_webstream_task/"):
            import mock_cam; return mock_cam.wire(s,q)
        if TIED["notls"] and s.who()=="phone" and s.server.server_address[1]==5904: s.close_connection=True; s.connection.close(); return
        if s.path.startswith("/webman/pingpong.cgi"):
            import hashlib
            if getattr(s.server,"tunnel",False) and "type=tunnel" not in (s.headers.get("Cookie") or ""): s.send_response(307); s.send_header("Location","https://elsewhere/"); s.send_header("Content-Length","0"); return s.end_headers()
            return s.out(json.dumps({"success":True,"ezid":hashlib.md5(PING[0].encode()).hexdigest()}).encode())
        if getattr(s.server,"tunnel",False) and "type=tunnel" not in (s.headers.get("Cookie") or ""): return s.out(b"<html>")
        a,m=q.get("api"),q.get("method"); LOG.append((a,m))
        if ASLEEP[0]: s.close_connection=True; s.send_response(502); s.send_header("Content-Length","0"); return s.end_headers()
        if a=="SYNO.API.Auth" and m=="login": LOGINS.append(s.server.server_address[1])
        if a=="SYNO.API.Info": return s.ok({n:{"path":"entry.cgi","minVersion":1,"maxVersion":7,**({"requestFormat":"JSON"} if n in JSONF else {})} for n in ["SYNO.API.Auth"]+["SYNO.FileStation."+x for x in "List Search Thumb Upload Download Sharing CreateFolder Rename CopyMove Delete Extract Compress DirSize MD5".split()]+EXTRA})
        if a=="SYNO.API.Auth":
            if m=="logout": SID["ok"]=None; return s.ok()
            if q["passwd"]!="p&ss=ё": return s.er(400)
            if q["account"]=="otp" and q.get("device_id")!="DEV":
                if not q.get("otp_code"): return s.er(403)
                if q["otp_code"]!="123456": return s.er(404)
            SID["n"]+=1; SID["ok"]=f"sid{SID['n']}"; TIED["of"][SID["ok"]]=s.who(); return s.ok({"sid":SID["ok"],"synotoken":"T","did":"DEV"})
        q.setdefault("_sid",(s.headers.get("Cookie") or "").replace("id=",""))
        if TIED["on"]:
            w=TIED["of"].get(q.get("_sid")); TIED["bad"]+=w!=s.who()
            if w is None: return s.er(119)
            if w!=s.who(): return s.er(150)
        elif q.get("_sid")!=SID["ok"] or not SID["ok"]: return s.er(119)
        if SID.get("moved")==q["_sid"]: return s.er(150)
        if a=="SYNO.DSM.Info" and m=="getinfo":
            if SERIAL.get("deny"): return s.er(105)
            p=s.server.server_address[1]; return s.ok({"model":"SA6400","serial":SERIAL.get(p,"20A0"),"uptime":SERIAL.get(("up",p),500000),"version_string":"DSM 7.2"})
        if a.split(".")[1]!="FileStation": return extra(s,q,a,m)
        A=a.split(".")[-1]
        def J(k): return json.loads(q[k])
        def it(p):
            f=FS[p]; return {"path":p,"name":p.split("/")[-1],"isdir":f["isdir"],"additional":{"size":f["size"],"real_path":"/volume1"+p,"owner":{"user":"anna","group":"users"},"perm":{"posix":755},"time":{"mtime":f["mtime"],"crtime":f["mtime"]},**({"volume_status":{"freespace":int(311*GB),"totalspace":int(7.2*1024*GB)}} if p.count("/")==1 else {})}}
        kids=lambda d:[p for p in FS if p.rsplit("/",1)[0]==d]
        if (A,m)==("List","list_share"): return s.ok({"shares":[it(p) for p in kids("")]})
        if (A,m)==("List","getinfo"): return s.ok({"files":[it(p) for p in J("path") if p in FS]})
        if (A,m)==("List","list"):
            d=J("folder_path"); return s.ok({"files":[it(p) for p in kids(d)]}) if d in FS else s.er(408)
        if A=="MD5":
            if m=="start": import hashlib; SID["md5"]=hashlib.md5(DATA.get(J("file_path"),b"0123456789")).hexdigest(); SID["mn"]=0; return s.ok({"taskid":"m1"})
            assert J("taskid")=="m1"; SID["mn"]+=1; return s.ok({"finished":SID["mn"]>1,"md5":SID["md5"] if SID["mn"]>1 else ""})
        if A=="Search":
            if m=="start": SID["q"]=J("pattern"),J("folder_path"); return s.ok({"taskid":"t1"})
            assert J("taskid")=="t1"
            if m=="list": return s.ok({"finished":True,"files":[it(p) for p in FS if SID["q"][0].lower() in p.split("/")[-1].lower() and any(p.startswith(r+"/") for r in SID["q"][1])]})
            return s.ok()
        if A=="Thumb":
            if "bare" in q["path"] and q["path"][0]=='"': return s.er(400)
            if "nothumb" in q["path"] or ("nolarge" in q["path"] and "large" in q["size"]): return s.er(408)
            i=sum(q["path"].strip('"').encode())%360
            from PIL import Image,ImageDraw; im=Image.new("RGB",(320,320),f"hsl({i},45%,62%)"); d=ImageDraw.Draw(im); d.ellipse((200,40,270,110),fill="#fff3c4"); d.polygon([(0,320),(110,130),(210,320)],fill=f"hsl({i},40%,35%)"); d.polygon([(120,320),(230,180),(320,320)],fill=f"hsl({i},40%,26%)")
            o=io.BytesIO(); im.save(o,"JPEG"); return s.out(o.getvalue(),"image/jpeg")
        if A=="Download":
            p=J("path"); assert isinstance(p,list)
            if p[0] not in FS: return s.er(408)
            if "cut" in p[0] and CUT[0]<2: # the line breaks in the middle, twice
                CUT[0]+=1; b=DATA[p[0]]; r=re.match(r"bytes=(\d+)-(\d*)",s.headers["Range"]); a0=int(r[1]); z=int(r[2] or len(b)-1); s.send_response(206); s.send_header("Content-Length",str(z-a0+1)); s.send_header("Content-Range",f"bytes {a0}-{z}/{len(b)}"); s.end_headers(); s.wfile.write(b[a0:a0+(z-a0)//3]); s.wfile.flush(); s.close_connection=True; return
            if s.headers.get("Range"): return ranged(s,DATA.get(p[0],b"0123456789"))
            return s.out(DATA.get(p[0],b'{"a":1}'),"application/json",{"Content-Disposition":"attachment"})
        if A=="Upload":
            n,b=q["_f"]; t=q["path"]+"/"+n; mode=SLICE["mode"]
            if s.headers.get("X-TYPE-NAME")=="SLICEUPLOAD" and mode!="old":
                k=s.headers.get("X-TMP-FILE"); SLICE["n"]+=1
                if k is None: k=f"/volume1/@tmp/up{SLICE['n']}"; SLICE["tmp"][k]=b""
                elif k not in SLICE["tmp"]: return s.er(1802)
                if SLICE["n"]==SLICE["cut"]: s.close_connection=True; s.connection.close(); return # the piece is lost
                SLICE["tmp"][k]+=b; SLICE["got"]+=len(b)
                if SLICE["n"]==SLICE["mute"]: s.close_connection=True; s.connection.close(); return # it is here, the answer is lost
                if s.headers["X-FILE-CHUNK-END"]!="true": return s.ok({"tmpfile":k})
                b=SLICE["tmp"].pop(k)
            if SLICE["taken"]>0: SLICE["taken"]-=1; return s.er(414) # two at once: one is refused, and there is no such file
            if t in FS and q["overwrite"]=="false": return s.ok({"blSkip":True})
            d=q["path"]
            while d and d not in FS: add(d,True); d=d.rsplit("/",1)[0]
            FS[t]=dict(isdir=False,size=len(b),mtime=int(q.get("mtime",now*1000))//1000); DATA[t]=b; return s.ok({"blSkip":False})
        if A=="CreateFolder":
            d=J("folder_path")[0]+"/"+J("name")[0]
            while d and d not in FS: add(d,True); d=d.rsplit("/",1)[0]
            return s.ok({"folders":[]})
        if A=="Rename":
            p=J("path")[0]; t=p.rsplit("/",1)[0]+"/"+J("name")[0]
            if t in FS: return s.er(1200)
            FS[t]=FS.pop(p)
            if p in DATA: DATA[t]=DATA.pop(p)
            return s.ok()
        if A=="Sharing" and m=="list": return s.ok({"links":LINKS,"total":len(LINKS)})
        if A=="Sharing" and m=="delete": LINKS[:]=[x for x in LINKS if x["id"] not in J("id")]; return s.ok()
        if A=="Sharing" and m=="clear_invalid": LINKS[:]=[x for x in LINKS if x["status"]=="valid"]; return s.ok()
        if A=="DirSize":
            if m=="start": p=J("path")[0]; SZ[p]=[0,sum(v["size"] for k,v in FS.items() if k.startswith(p+"/") and not v["isdir"])]; return s.ok({"taskid":p})
            if m=="stop": return s.ok()
            z=SZ[J("taskid")]; z[0]+=1; return s.ok({"finished":z[0]>1,"total_size":z[1] if z[0]>1 else 0,"num_dir":1,"num_file":2})
        if A=="Compress":
            if m=="start":
                p=J("dest_file_path"); assert p not in FS and J("format") in("zip","7z") and J("level") in("moderate","store","best"); add(p,False,1234); DATA["pw"]=q.get("password"); return s.ok({"taskid":"c1"})
            return s.ok({"finished":True,"dest_file_path":"x"})
        if A=="Extract":
            if m=="status": return s.ok({"finished":True,"progress":1})
            pw=json.loads(q.get("password",'""')); p=J("file_path"); assert p in FS
            if "secret" in p and pw!="1234": return s.er(1403)
            if m=="list": return s.ok({"items":[{"itemid":1,"name":"Фото" if q.get("codepage") else "Ôîòî","path":"a","is_dir":True,"size":0},{"itemid":2,"name":"b.txt","path":"b.txt","is_dir":False,"size":77}],"total":2})
            d=J("dest_folder_path"); assert d in FS,d; add(d+"/b.txt",False,77); return s.ok({"taskid":"e1"})
        if A=="Sharing": J("path"); assert re.fullmatch(r'"\d{4}-\d\d-\d\d"',q.get("date_expired",'"2026-01-01"')); return s.ok({"links":[{"url":"https://nas.example:5001/sharing/aB3dE","error":0}]})
        if A=="Delete" and m=="delete": [(FS.pop(p),DATA.pop(p,0)) for p in J("path")]; return s.ok()
        if A in("Delete","CopyMove"):
            if m=="start":
                for p in [y for x in J("path") for y in list(FS) if A=="Delete" and y.startswith(x+"/")]: FS.pop(p)
                for p in J("path"):
                    if A=="CopyMove":
                        t=J("dest_folder_path")+"/"+p.split("/")[-1]; assert J("overwrite") or t not in FS,"would overwrite "+t
                        for k in [k for k in list(FS) if k==p or k.startswith(p+"/")]: FS[t+k[len(p):]]=dict(FS[k]); DATA[t+k[len(p):]]=DATA.get(k,b"0123456789"); (FS.pop(k) if J("remove_src") and k!=p else None)
                    if A=="Delete" or J("remove_src"): FS.pop(p)
                return s.ok({"taskid":"x1"})
            assert J("taskid")=="x1"; return s.ok({"finished":True,"progress":1})
        s.er(103)
import datetime,random,time,io
EXTRA=["SYNO.Core.System","SYNO.Core.System.Utilization","SYNO.Storage.CGI.Storage","SYNO.DSM.Network","SYNO.Core.Package","SYNO.Core.Package.Control","SYNO.Core.Package.Server","SYNO.Core.Package.Installation","SYNO.Core.Package.Installation.Download","SYNO.Core.Package.Uninstallation","SYNO.Core.Package.Setting.Volume","SYNO.Docker.Container","SYNO.Core.CurrentConnection","SYNO.Core.SyslogClient.Log","SYNO.Core.Upgrade.Server","SYNO.Core.DSMNotify","SYNO.Core.DSMNotify.Strings"]+[f"SYNO.{t}.{x}" for t in("Foto","FotoTeam") for x in "Browse.Item Browse.Timeline Browse.Album Browse.NormalAlbum Browse.Person Browse.Geocoding Search.Search Thumbnail Download Upload.Item".split()]
def ranged(s,b):
    a,z=re.match(r"bytes=(\d+)-(\d*)",s.headers["Range"]).groups(); a=int(a); z=int(z) if z else len(b)-1; c=b[a:z+1]
    s.send_response(206); s.send_header("Content-Type","application/octet-stream"); s.send_header("Content-Length",str(len(c))); s.send_header("Content-Range",f"bytes {a}-{z}/{len(b)}"); s.end_headers(); s.wfile.write(c)
SLICE={"taken":0,"mode":"new","n":0,"cut":0,"mute":0,"got":0,"tmp":{}}; NON_ADMIN=[False]; DOWN=[]; PHOTOS=[]; UP=[]
def seed_photos(n=20000):
    r=random.Random(4); t=int(now)-3600; PHOTOS.clear()
    for i in range(n):
        PHOTOS.append(dict(id=90000-i,filename=f"IMG_{90000-i}."+("mp4" if i%17==5 else "jpg"),filesize=r.randint(2,9)*10**6,time=t+10800,type="video" if i%17==5 else "photo",folder_id=1,owner_user_id=2,additional={"thumbnail":{"cache_key":f"{90000-i}_1","unit_id":90000-i,"sm":"ready","m":"ready","xl":"ready"},"resolution":{"width":4000,"height":3000}}))
        t-=int(r.expovariate(1/9000)) if r.random()<.93 else 86400*r.randint(1,6)
seed_photos()
T4=4000787030016; T2=2000398934016
def dk(i,m,z,t,pool,st="normal",sm="normal"): return dict(id=f"sata{i}",name=f"Drive {i}",longName=f"Диск {i}",vendor="Seagate",model=m,size_total=str(z),temp=t,status=st,smart_status=sm,used_by=pool,serial=f"TEST{i:04}",firm="SC60",unc=0)
DISKS=[dk(1,"ST4000VN006",T4,33,"reuse_1"),dk(2,"ST2000VN004",T2,35,"reuse_1"),dk(3,"ST4000VN006",T4,34,"reuse_1"),dk(4,"ST2000VN004",T2,36,"reuse_1"),dk(5,"ST4000VN006",T4,34,"reuse_1"),dk(6,"ST2000VN004",T2,37,"reuse_1"),dk(7,"ST4000VN006",T4,31,"reuse_1"),dk(8,"ST4000VN006",T4,30,"", "not_use"),dk(9,"ST2000VN004",T2,32,"","not_use"),dk(10,"ST2000VN004",T2,38,"","normal","warning"),dk(11,"MG08ACA16T",16000900661248,41,"reuse_2"),dk(12,"MG08ACA16T",16000900661248,42,"reuse_2"),dict(id="nvme0n1",name="M.2 Drive 1",model="SK hynix",size_total="256060514304",temp=44,status="normal",smart_status="normal",used_by="reuse_3")]
def cat(i,n,v,**k): return dict(dict(id=i,dname=n,version=v,desc=n+" для NAS",link="https://example.com/"+i+".spk",md5="ab"*16,size=12345678,deppkgs=None,conflictpkgs=None,qinst=True,qupgrade=True,maintainer="Synology Inc.",changelog="<ol><li>Исправлены ошибки.</li><li>Стало быстрее.</li></ol>"),**k)
FAVNO=[0]; FAV=set(); PPL=[]; PLG=[]; ALC=[]; PEOPLE=[0]; FACES=[]; UNX=[]; EXV=[]; RUNS=[]; PEND={}; CAT=dict(slow=0,off=False,fail=0,vol=True,deny="",same="",dl={},syno=[cat("SynologyPhotos","Synology Photos","1.8.2",deppkgs={"ContainerManager":{}}),cat("ContainerManager","Container Manager","24.0.2",is_security_version=True),cat("HyperBackup","Hyper Backup","4.1.2"),cat("WebDAVServer","WebDAV Server","2.4.10"),cat("NoteStation","Note Station","2.7.0",deppkgs={"NodeX":{}}),cat("NodeX","Node X","20.1"),cat("Mail","Mail Server","1.7",qinst=False)],other=[cat("tvh","Tvheadend","4.3",maintainer="SynoCommunity")]); PT={}; PLOG=[]
PK={"SynologyPhotos":["Synology Photos","1.8.2","running"],"FileStation":["File Station","1.4.1","running"],"ContainerManager":["Container Manager","24.0.2","running"],"HyperBackup":["Hyper Backup","4.1.2","stop"]}
DC={"adguard":["adguard/adguardhome:latest","running"],"jellyfin":["jellyfin/jellyfin:latest","running"],"test-db":["postgres:16","exited"]}
CERTIN={}
BAN={"deny":{},"allow":{}}; CONF={"Core.SmartBlock":dict(enabled=False,untrust_try=5,untrust_minute=1,untrust_lock=30,trust_try=10,trust_minute=1,trust_lock=30),"Core.Security.AutoBlock":dict(enable=False,attempts=10,within_mins=5,expire_day=0),"WebDAV.Common":dict(enable_anonymous=False,enable_customized_max_connections=False,enable_depth_infinity=False,enable_http=True,enable_https=False,http_port=5005,https_port=5006,max_connections=32),"Core.Terminal":dict(enable_ssh=False,enable_telnet=False,ssh_port=22,forbid_console=False,ssh_cipher=["a","b"]),"Core.Web.DSM":dict(http_port=5000,https_port=5001,enable_https=True,enable_https_redirect=False,enable_hsts=False,fqdn=None,server_header="nginx"),
"Core.User.PasswordPolicy":dict(enable_reset_passwd_by_email=False,password_must_change=False,strong_password=dict(exclude_username=True,history_num=0,included_numeric_char=True,included_special_char=False,min_length=8,min_length_enable=True,mixed_case=True)),"Core.User.PasswordExpiry":dict(password_expire_enable=False,mail_notification_days=""),"Core.SNMP":dict(enable_snmp=False,rocommunity="",stuck=False),
"Core.FileServ.SMB":dict(enable_samba=True,workgroup="WORKGROUP",smb_min_protocol=1,smb_max_protocol=3,smb_encrypt_transport=1,enable_server_signing=1,disable_shadow_copy=False,disable_strict_allocate=False,enable_access_based_share_enum=False,enable_aio_read=True,enable_delete_vetofiles=False,enable_dirsort=False,enable_durable_handles=False,enable_enhance_log=False,enable_fruit_locking=False,enable_kerberos=False,enable_local_master_browser=False,vetofile="",enable_brand_new=False),
"Core.Network":dict(arp_ignore=True,dns_manual=True,dns_primary="192.168.1.1",dns_secondary="",enable_ip_conflict_detect=True,enable_windomain=False,gateway="192.168.1.1",gateway_info=dict(ifname="ovs_eth0",ip="192.168.1.140",mask="255.255.255.0",status="connected",type="ovseth",use_dhcp=False),ipv4_first=False,multi_gateway=False,server_name="SA6400",v6gateway="")}
SH=[dict(name=n,desc=d,vol_path="/volume1",is_usb_share=False,hidden=False,hide_unreadable=False,encryption=0,enable_recycle_bin=True,recycle_bin_admin_only=True,quota_value=0,share_quota_used=52430) for n,d in [("Документы",""),("photo","Общие фото"),("backup","Копии")]]
US=[dict(name=n,description=d,email="",expired=e,cannot_chg_passwd=False,passwd_never_expire=True) for n,d,e in [("admin","System default user","now"),("otp","","normal"),("anna","Планшет","normal")]]
GR={"administrators":["admin","otp"],"users":["admin","otp","anna"],"семья":["anna"]}; PERM={}; TASKS=[dict(id=3,name="Очистка корзины",action="Очистить корзины",enable=True,can_run=True,can_delete=True,can_edit=True,next_trigger_time="2026-12-23 03:00",owner="root",real_owner="root")]
CE=[dict(id="aa",desc="",is_default=True,valid_till="Mar 12 10:00:00 2027 GMT",subject=dict(common_name="nas.example",sub_alt_name=["nas.example"]),issuer=dict(common_name="R11",organization="Let's Encrypt"),services=[dict(display_name="DSM Desktop Service",service="default",owner="root",isPkg=False,subscriber="system")]),dict(id="bb",desc="Старый",is_default=False,valid_till="Jan 02 10:00:00 2026 GMT",subject=dict(common_name="synology"),issuer=dict(common_name="Synology"),services=[])]
PX=[]; QS=[]
EXTRA+=["SYNO."+n for n in CONF]+["SYNO.Core.Share","SYNO.Core.Share.Permission","SYNO.Core.User","SYNO.Core.User.Group","SYNO.Core.Group","SYNO.Core.Group.Member","SYNO.Core.TaskScheduler","SYNO.Core.Certificate","SYNO.Core.Certificate.CRT","SYNO.Core.Certificate.Service","SYNO.Core.AppPortal.ReverseProxy"]
NOTES=[]
JSONF={"SYNO.Core.DSMNotify","SYNO.Core.DSMNotify.Strings","SYNO.Core.Terminal","SYNO.Core.SNMP","SYNO.Core.Certificate.CRT"} # these want strings in quotes
EXTRA+=["SYNO.Core.Security.AutoBlock.Rules"]; JSONF=set(JSONF)|{"SYNO.Core.Security.AutoBlock.Rules","SYNO.Core.Package.Installation","SYNO.Core.Package.Installation.Download","SYNO.Core.Package.Uninstallation","SYNO.Core.Package.Setting.Volume"}
NB=[dict(object_id="1_A",title="",preset=True,stack="",items=[]),dict(object_id="1_B",title="Дача",preset=False,stack="",items=[])]
CBX='<input class="syno-notestation-editor-checkbox" src="data:x" type="image">'
NT={}
def note(i,t,c,nb,age,tag=(),**k): NT[i]=dict(object_id=i,title=t,content=c,brief=re.sub("<[^>]+>"," ",c)[:150],parent_id=nb,mtime=int(now-age),ver="v1-"+i,tag=list(tag),attachment={},encrypt=False,recycle=False,**k)
note("1_n1","Грядки на даче","<div><b>Пульт</b> не сработал со второго раза.</div><div>"+CBX+"Купить батарейку CR2032</div><div>"+CBX.replace('checkbox"','checkbox syno-notestation-editor-checkbox-checked"')+"Смазать рейку</div><h2>Телефон мастера</h2><div><a href=\"tel:+70000000000\">Позвонить</a></div>","1_B",3600,["дача"])
note("1_n2","Список дисков","<div>Два новых по 4 ТБ</div><img class=\"syno-notestation-image-object\" src=\"webman/transparent.gif\" ref=\"R1\" width=\"300\"><script>window.pwned=1</script><img src=x onerror=\"window.pwned=1\"><a href=\"javascript:window.pwned=1\" id=\"list\">злая ссылка</a><table><tbody><tr><td>Диск 1</td><td>33°</td></tr></tbody></table>","1_A",90000)
NT["1_n2"]["attachment"]={"f1":dict(ref="R1",name="фото.jpg",type="image/jpeg",size=1000),"f2":dict(name="Гарантия.pdf",type="application/pdf",size=313000)}
note("1_n3","Пароли","U2FsdGVkX1","1_A",200000); NT["1_n3"]["encrypt"]=True
for k in range(12): note(f"1_m{k}",["Рецепт шашлыка","Маршрут на выходные","Идеи для ремонта","Что взять в отпуск"][k%4]+f" {k+1}","<div>Несколько строк текста, чтобы было видно, как выглядит начало заметки в списке.</div>","1_A" if k%3 else "1_B",300000+k*90000)
SLOW=[0]; VN=[1]; TORR=[]
DT=[dict(id="dbid_1",title="ubuntu-26.04-desktop-amd64.iso",size=6200000000,status="downloading",type="bt",additional=dict(detail=dict(destination="video"),transfer=dict(size_downloaded=2500000000,speed_download=21000000,speed_upload=900000))),dict(id="dbid_2",title="Лекции по сетям",size=1400000000,status="paused",type="bt",additional=dict(detail=dict(destination="video"),transfer=dict(size_downloaded=300000000,speed_download=0,speed_upload=0)))]
def extras(s,q,n,m):
    J=lambda k:json.loads(q[k]); QS.append((n,m,{k:v for k,v in q.items() if k!="_sid"}))
    if n=="NoteStation.Notebook":
        if m=="list": return s.ok({"notebooks":NB})
        if m=="create": NB.append(dict(object_id=f"1_N{len(NB)}",title=J("title"),items=[])); return s.ok(NB[-1])
    if n=="NoteStation.Tag":
        t={}; [t.setdefault(x,[]).append(i) for i,v in NT.items() for x in v["tag"]]; return s.ok({"tags":[dict(tag_id=k+"@1",title=k,items=v) for k,v in t.items()]})
    if n=="NoteStation.FTS": w=J("keyword").lower(); return s.ok({"matches":[{k:v for k,v in x.items() if k!="content"} for x in NT.values() if w in (x["title"]+x["content"]).lower()],"offset":0})
    if n=="NoteStation.Note":
        if m=="list":
            f=J("filter"); l=sorted([x for x in NT.values() if x["recycle"]==f["recycle"]],key=lambda x:-x["mtime"])[J("offset"):J("offset")+J("limit")]; return s.ok({"notes":[{k:v for k,v in x.items() if k not in("content","tag","attachment")} for x in l],"total":len(l)})
        if m=="create": time.sleep(SLOW[0]); i=f"1_c{len(NT)}"; note(i,J("title"),"",J("parent_id"),0); return s.ok({k:v for k,v in NT[i].items()})
        if m=="download":
            x=NT[J("object_id")]; assert J("format")=="raw" and J("file_id") in x["attachment"]; from PIL import Image; o=io.BytesIO(); Image.new("RGB",(600,340),"#7a8fd0").save(o,"JPEG"); return s.out(o.getvalue(),"image/jpeg",{"Content-Disposition":"attachment"})
        i=J("object_id")
        if m=="get": return s.ok(NT[i]) if i in NT else s.er(1000)
        if m=="set":
            x=NT[i]
            if J("ver")!=x["ver"] or not J("check_conflict"): return s.er(1064)
            for k in("title","content","brief","tag","parent_id"):
                if k in q: x[k]=J(k)
            if "attachment" in q:
                for a in J("attachment"):
                    if a["action"]=="delete": x["attachment"].pop(a["file_id"])
                    else: FILESIN.append((a,q.get("_files"))); x["attachment"][f"n{len(x['attachment'])}"]=dict(ref=a.get("ref",""),name=a["source"],size=5)
            VN[0]+=1; x["ver"]=f"v{VN[0]}-{i}"; x["mtime"]=int(time.time()); return s.ok({"data":[dict(object_id=i,ver=x["ver"],mtime=x["mtime"])]})
        if m=="delete": [NT[k].update(recycle=True) if J("recycle") else NT.pop(k) for k in i]; return s.ok()
        if m=="restore": [NT[k].update(recycle=False) for k in i]; return s.ok()
    if n=="Docker.Container.Resource": return s.ok({"resources":[dict(name=k,cpu=round(random.random()*30,2) if v[1]=="running" else 0,memory=210000000 if v[1]=="running" else 0,memoryPercent=6.3) for k,v in DC.items()]})
    if n=="Docker.Container.Log":
        LG[0]+=1; kw=J("keyword") if "keyword" in q else ""; l=[dict(created=f"2026-12-22T00:{40+k//60:02}:{k%60:02}.5Z",docid=str(k),stream="stderr" if k%9==0 else "stdout",text=f"[inf] request {k} GET /health 200" if k%9 else f"[err] slow query {k}") for k in range(40+LG[0])]; assert J("name") in DC; return s.ok({"logs":[x for x in l if kw in x["text"]][::-1][:300],"total":len(l)})
    if n=="Core.System.Process": return s.ok({"process":[dict(command=c,cpu=u,mem=k,pid=1000+j) for j,(c,u,k) in enumerate([("synofoto-face-extraction",47,812000),("jellyfin",22,640000),("postgres",6,310000),("smbd",3,42000),("nginx",1,30000)])]})
    if n=="DownloadStation.Task":
        if m=="list": return s.ok({"tasks":DT,"total":len(DT)})
        if m=="create":
            if "_files" in q: TORR.append(q["_files"]); return s.ok()
            DT.append(dict(id=f"dbid_{len(DT)+1}",title=q["uri"][:40],size=0,status="waiting",additional=dict(detail=dict(destination=q.get("destination","")),transfer={}))); return s.ok()
        t=next(t for t in DT if t["id"]==q["id"])
        if m=="delete": DT.remove(t)
        else: t["status"]={"pause":"paused","resume":"downloading"}[m]
        return s.ok([dict(id=q["id"],error=0)])
    if n=="DownloadStation.RSS.Site": return s.ok({"sites":[dict(id="1",title="Новости дистрибутивов",url="https://x",last_update=int(now))]})
    if n=="DownloadStation.RSS.Feed": return s.ok({"feeds":[dict(title="Debian 14",size="4 GB",time=int(now),download_uri="magnet:?xt=urn:btih:abc")]})
    s.er(103)
LG=[0]; FILESIN=[]
SERIAL={}; EXTRA=EXTRA+["SYNO.DSM.Info"]
X4=["SYNO."+x for x in "NoteStation.Notebook NoteStation.Tag NoteStation.FTS NoteStation.Note Docker.Container.Resource Docker.Container.Log Core.System.Process DownloadStation.Task DownloadStation.RSS.Site DownloadStation.RSS.Feed".split()]
EXTRA+=X4+["SYNO.FileStation.MD5"]; JSONF|={x for x in X4 if "Note" in x or "Docker" in x}
def settings(s,q,n,m):
    J=lambda k:json.loads(q[k]); QS.append((n,m,{k:v for k,v in q.items() if k!="_sid"})); T=(lambda k:J(k)) if "SYNO."+n in JSONF else (lambda k:q[k])
    if n=="Core.Security.AutoBlock.Rules":
        if m=="get": i=J("ip"); return s.ok({"type":next((t for t in BAN if i in BAN[t]),"NA"),"record_date":0,"expire_date":0})
        l=BAN[J("type")]; o=BAN["allow" if J("type")=="deny" else "deny"]
        if m=="list": a=J("offset"); k=sorted(l); return s.ok({"ip_info":[dict(ip=i,record_date=l[i][0],expire_date=l[i][1],country="",is_public_ip=False) for i in k[a:a+J("limit")]],"offset":a,"total":len(l)})
        assert isinstance(J("ip"),list),q
        if m=="create":
            assert J("overwrite") is False
            for i in J("ip"):
                if i not in o: l[i]=[int(time.time()),int(time.time())+J("block_days")*86400 if J("block_days") else 0]
            return s.ok()
        if any(i not in l for i in J("ip")): return s.er(5106)
        for i in J("ip"): l.pop(i)
        return s.ok()
    if n in CONF:
        if m=="get": return s.ok(CONF[n])
        if n=="Core.Security.AutoBlock": assert J("enable_expire")==(J("expire_day")>0),q
        for k,o in CONF[n].items():
            if k=="stuck" or o is None or n=="Core.Region.NTP" and k in("date","hour","minute","second","now","timestamp"): continue
            if k not in q: return s.er(114)
            CONF[n][k]=T(k) if isinstance(o,str) else J(k)
        return s.ok()
    if n=="Core.Share":
        if m=="list": ad=J("additional"); QT=dict(recyclebin=("enable_recycle_bin","recycle_bin_admin_only"),advance_setting=("hide_unreadable",),share_quota=("quota_value","share_quota_used")); hide={k for g,ks in QT.items() if g not in ad for k in ks}; return s.ok({"shares":[{k:v for k,v in x.items() if k not in hide and k not in("name_org","enc_passwd","share_quota")} for x in SH]})
        if m=="delete": SH[:]=[x for x in SH if x["name"] not in J("name")]; return s.ok()
        i=J("shareinfo"); assert i["vol_path"].startswith("/volume")
        if m=="create": SH.append(dict(i,is_usb_share=False,encryption=0)); return s.ok({"name":i["name"]})
        x=next(x for x in SH if x["name"]==q["name"]); assert i["encryption"]==(x["encryption"]>0); i=dict(i,encryption=x["encryption"]); x.update(i)
        if "share_quota" in i: x["quota_value"]=i["share_quota"]
        return s.ok()
    if n=="Core.Share.Permission":
        k=(q["name"],q["user_group_type"]); names=[u["name"] for u in US] if "user" in k[1] else list(GR)
        if m=="set":
            for p in J("permissions"): PERM[k+(p["name"],)]=p
            return s.ok()
        return s.ok({"items":[dict(dict(is_admin=False,is_custom=False,is_deny=False,is_readonly=False,is_writable=x in("otp","administrators"),inherit="rw" if x=="otp" else "-"),**{**PERM.get(k+(x,),{}),'name':x}) for x in names]})
    if n=="Core.User":
        if m=="list": return s.ok({"users":US})
        if m=="delete": US[:]=[u for u in US if u["name"]!=q["name"]]; return s.ok()
        d=dict(description=q["description"],email=q["email"],expired=q["expired"],cannot_chg_passwd=J("cannot_chg_passwd"),passwd_never_expire=J("passwd_never_expire"))
        if m=="create": assert q["password"]; US.append(dict(d,name=q["name"])); return s.ok()
        next(u for u in US if u["name"]==q["name"]).update(d,name=q["new_name"]); return s.ok()
    if n=="Core.User.Group": [GR[g].append(q["name"]) for g in J("join_group")]; return s.ok()
    if n=="Core.Group":
        if m=="list": return s.ok({"groups":[dict(name=g,description="") for g in GR]})
        if m=="create": GR[q["name"]]=[]; return s.ok()
        [GR.pop(g) for g in J("name")]; return s.ok()
    if n=="Core.Group.Member":
        g=GR[q["group"]]
        if m=="list": return s.ok({"users":[dict(name=x) for x in g]})
        g+=J("add_member"); [g.remove(x) for x in J("remove_member")]; return s.ok()
    if n=="Core.TaskScheduler":
        if m=="list": return s.ok({"tasks":TASKS+[dict(id=-1,name=k,type="event_script",enable=v["enable"],owner="root",action="Run",can_run=True,can_edit=True,can_delete=True,next_trigger_time="Boot-up") for k,v in EVT.items()]})
        if m=="get": return s.ok(TDET[J("id")]) if J("id") in TDET else s.er(4801)
        if m=="get_history_status_list": return s.ok([dict(exit_code=0,exit_type="normal",start_time="2026-12-28 03:00:01",stop_time="2026-12-28 03:00:02",timestamp="1766880001"),dict(exit_code=127,exit_type="normal",start_time="2026-12-27 03:00:01",timestamp="1766793601")])
        if m=="get_history_log": return s.er(4800)
        if m=="delete": TASKS[:]=[t for t in TASKS if t["id"] not in [z["id"] for z in J("tasks")]]; return s.ok()
        if m in("create","set"): return task_put(s,q,m)
        if m=="set_enable":
            for z in J("status"):
                t=next(x for x in TASKS if x["id"]==z["id"]); assert z["real_owner"]==t["real_owner"]; t["enable"]=z["enable"]
        return s.ok()
    if n=="Core.Certificate.CRT":
        if m=="list": return s.ok({"certificates":CE})
        if m=="set": [c.update(is_default=c["id"]==J("id")) for c in CE]
        if m=="delete": CE[:]=[c for c in CE if c["id"] not in J("ids")]
        return s.ok()
    if n=="Core.Certificate.Service":
        x=J("settings")[0]; [c.update(services=[y for y in c["services"] if y["display_name"]!=x["service"]["display_name"]]+([x["service"]] if c["id"]==x["id"] else [])) for c in CE]; return s.ok()
    if n=="Core.AppPortal.ReverseProxy":
        if m=="list": return s.ok({"entries":PX})
        if m=="create": PX.append(dict(J("entry"),UUID="u1")); return s.ok()
        if m=="update":
            e=J("entry"); i=[k for k,x in enumerate(PX) if x["UUID"]==e.get("UUID")]
            if not i: return s.er(4154)
            PX[i[0]]=e; return s.ok()
        PX[:]=[x for x in PX if x["UUID"] not in J("uuids")]; return s.ok()
    s.er(103)
def conts(s,m,q):
    nm=q.get("name","").strip('"')
    if m=="get":
        if nm not in CP: return False
        p,hc,mt=CP[nm]; s.ok({"profile":p,"details":{"HostConfig":hc,"Config":{"Cmd":["x"],**({} if CF.get("soft") and nm.endswith("-polka") else {"Labels":{"traefik.enable":"true","org.opencontainers.image.version":nm}})},"NetworkSettings":{"Networks":{"lan":{"IPAMConfig":{} if CF.get("soft") and nm.endswith("-polka") else {"IPv4Address":"172.20.0.5"},"Aliases":[nm,"0123456789ab"]}}},"Mounts":mt}}); return True
    if m=="create":
        p=json.loads(q["profile"]); DK.append(("create",p["name"])); assert p["name"] not in DC,p["name"]; assert "id" not in p and json.loads(q["is_run_instantly"]) is False
        if CF["make"] and (CF["make"]=="all" or not p["name"].endswith("-polka")): s.er(1202); return True
        old=CP[p["name"].replace("-polka","")] if p["name"].replace("-polka","") in CP else CP["jellyfin-polka"]
        DC[p["name"]]=[p["image"],"created"]; CP[p["name"]]=[p,dict(old[1],Memory=p["memory_limit"],**({"Devices":None} if CF["lose"] else {})),[]]; s.ok({"name":p["name"]}); return True
    if m in("start","stop","delete"):
        DK.append((m,nm))
        if m=="delete": assert DC[nm][1]!="running"; DC.pop(nm); CP.pop(nm,None)
        else: DC[nm][1]="running" if m=="start" else "exited"
        if m=="start" and CF["run"]==nm: DC[nm][1]="exited"
        s.ok(); return True
    return False
def extra(s,q,a,m):
    if a=="SYNO.Core.ExternalDevice.Storage.USB" and "usb" in PLUG: PLUG["n"]=PLUG.get("n",0)+1; assert json.loads(q["additional"])==["all"]; return s.ok({"devices":PLUG["usb"]})
    if a in X4: return extras(s,q,a[5:],m)
    if a in["SYNO."+n for n in CONF] or a in EXTRA[EXTRA.index("SYNO.Core.Share"):] and a not in X4 and 'MD5' not in a: return settings(s,q,a[5:],m)
    J=lambda k:json.loads(q[k]); n=a[5:]
    if n.startswith("Foto"):
        space,n=n.split(".",1)
        if n=="Browse.Timeline":
            if q.get("timeline_group_unit")!='"day"': return s.ok({"section":[{"offset":0,"limit":0,"list":[]}]})
            d=[]
            for p in PHOTOS:
                x=datetime.datetime.fromtimestamp(p["time"],datetime.timezone.utc); k=(x.year,x.month,x.day)
                if d and (d[-1]["year"],d[-1]["month"],d[-1]["day"])==k: d[-1]["item_count"]+=1
                else: d.append(dict(year=k[0],month=k[1],day=k[2],item_count=1))
            return s.ok({"section":[{"offset":0,"limit":len(PHOTOS),"list":d}]})
        if n=="Browse.Item" and m=="get" and J("id")[0]>=900000: u=UP[J("id")[0]-900000]; return s.ok({"list":[{"id":J("id")[0],"filename":u[0],"filesize":u[1]}]})
        if n=="Browse.Item" and m=="set_favorite": assert q["version"]=="7" and isinstance(J("favorite"),bool),q; [(FAV.add if J("favorite") else FAV.discard)(i) for i in J("id")]; return s.ok()
        if n=="Browse.Item" and m=="list_with_filter":
            assert ("favorite" in q)==(q["version"]=="7") and J("sort_by")=="takentime",q; src=[p for p in PHOTOS if p["id"] in FAV] if "favorite" in q else [p for p in PHOTOS if J("item_type")==[-2] and p["type"]=="video"]; o,l=J("offset"),J("limit"); return s.ok({"list":src[o:o+l]})
        if n=="Browse.Item" and "favorite" in q.get("additional","") and (q["version"]!="7" or FAVNO[0]): return s.er(104 if FAVNO[0] else 120)
        if n=="Browse.Item" and m=="get" and J("additional")==["favorite"]: return s.ok({"list":[{"id":J("id")[0],"additional":{"favorite":J("id")[0] in FAV}}]})
        if n=="Browse.Item":
            if m=="delete": ids=J("id"); PHOTOS[:]=[p for p in PHOTOS if p["id"] not in ids]; return s.ok()
            if m=="get": return s.ok({"list":[dict(next(p for p in PHOTOS if p["id"]==J("id")[0]),additional={"resolution":{"width":4096,"height":3072},"exif":{"camera":"OnePlus 13","aperture":"F1.6","iso":"100","exposure_time":"1/250","focal_length":"6 mm"},"address":{"city":"Суздаль","country":"Россия"},"person":[],"tag":[]})]})
            o,l=J("offset"),J("limit"); src=PHOTOS
            if "album_id" in q or "person_id" in q or "geocoding_id" in q: src=PHOTOS[300:340]
            return s.ok({"list":src[o:o+l]})
        if n=="Search.Search": J("keyword"); o,l=J("offset"),J("limit"); return s.ok({"list":PHOTOS[100:130][o:o+l]})
        th=lambda i:{"thumbnail":{"cache_key":f"{i}_1","unit_id":i,"sm":"ready"}}
        if n=="Browse.Album" and m=="set_cover": ALC.append((J("id"),J("id_item"))); return s.ok()
        if n=="Browse.Album":
            sh={1:dict(privacy_type="private",permission=[dict(name="anna",role="view"),dict(name="misha",role="download"),dict(name="family",role="view",type="group")]),2:dict(privacy_type="public-view",permission=[],enable_password=True)} if "sharing_info" in q.get("additional","") else {}
            assert not sh or q["version"]=="2",q; return s.ok({"list":[dict(id=i,name=x,item_count=40+i,passphrase="",type="normal",shared=i in(1,2),additional=dict(th(80000+i*61),sharing_info=sh.get(i,{}))) for i,x in enumerate(["Суздаль, осень","Мотосезон","Дача","Ремонт","Новый год"])]})
        if n=="Browse.Person":
            if not PPL: PPL.extend(dict(id=i,name=x,item_count=120+i,show=True,cover=81000+i*47) for i,x in enumerate(["Аня","Папа","","Миша"]))
            if m!="list": PLG.append((m,{k:v for k,v in q.items() if k not in("api","method","_sid","additional")}))
            who=lambda i:next(p for p in PPL if p["id"]==i)
            if m=="set": who(J("id"))["name"]=J("name"); return s.ok()
            if m=="show": [who(i).update(show=J("show")) for i in J("id")]; return s.ok()
            if m=="set_cover": who(J("id"))["cover"]=J("photo_id"); return s.ok()
            if m=="merge": assert q["version"]=="2"; t=who(J("target_id")); t["name"]=J("name"); [(t.update(item_count=t["item_count"]+who(i)["item_count"]),PPL.remove(who(i))) for i in J("merged_id")]; return s.ok({"person":t})
            l=[p for p in PPL+[dict(id=4+i,name="",item_count=124+i,show=True,cover=81188+i*47) for i in range(PEOPLE[0])] if p["show"] or q.get("show_hidden")=="true"]; o=J("offset"); return s.ok({"list":[dict(p,additional={"thumbnail":{"cache_key":f"{p['cover']}_1"}}) for p in l[o:o+J("limit")]]})
        if n=="Browse.Geocoding": return s.ok({"list":[dict(id=1,name="Суздаль",item_count=88,additional=th(82000))]})
        if n=="Browse.NormalAlbum": assert J("name") and isinstance(J("item"),list); return s.ok({"album":{"id":9}})
        if n=="Download" and "norange" in str(q.get("cache_key","")):
            b=bytes((i*7+i//251)%256 for i in range(700000)); s.send_response(200); s.send_header("Content-Type","video/mp4")
            if "nolen" in q["cache_key"]: s.send_header("Connection","close"); s.close_connection=True
            else: s.send_header("Content-Length",str(len(b)))
            s.end_headers()
            try: s.wfile.write(b)
            except OSError: pass
            return
        if n=="Download": J("unit_id"); return ranged(s,b"0123456789") if s.headers.get("Range") else s.out(b"JPEGDATA","image/jpeg",{"Content-Disposition":"attachment"})
        if n=="Upload.Item":
            nm,d=q["_f"]; assert J("name")==nm and J("folder")==["PhotoLibrary"] and J("duplicate") in("ignore","rename","overwrite")
            if any(u[0]==nm for u in UP) and J("duplicate")=="ignore": return s.ok({"action":"ignore","id":900000+[u[0] for u in UP].index(nm)})
            nm=nm if J("duplicate")!="rename" or all(u[0]!=nm for u in UP) else nm.replace(".","_1.",1)
            UP.append((nm,len(d))); return s.ok({"action":"new","id":2})
        if n=="Thumbnail":
            assert J("type") in("unit","person") and J("cache_key")
            if J("type")=="person": FACES.append((J("id"),J("cache_key"))); assert "size" not in q and J("id")<900,q; q=dict(q,size='"sm"')
            J("size"); q2=dict(q,path=json.dumps(q["id"]*3)); q2.update(api="SYNO.FileStation.Thumb",method="get"); return s.go(q2)
    if NON_ADMIN[0]: return s.er(105)
    if n=="Core.ExternalDevice.UPS" and PLUG.get("ups") and m=="set": PLUG["set"]=q; PLUG["ups"].update({k:json.loads(q[k]) for k in ("delay_time","shutdown_device") if k in q}); return s.ok()
    if n=="Core.ExternalDevice.UPS" and PLUG.get("ups"): return s.ok(dict(PLUG["ups"],snmp_community="SECRET"))
    if n=="Core.System":
        if m=="info": return s.ok(dict(model="SA6400",firmware_ver=FWV[0],up_time="1132:14:09",cpu_vendor="Intel",cpu_family="Core i3",cpu_series="8100",ram_size=32768,sys_temp=46,serial="TEST-0001",time="2026-12-21 23:50:00"))
        DOWN.append((m,q.get("local"))); return s.ok()
    if n=="Core.System.Utilization":
        r=random.random; return s.ok({"cpu":{"user_load":int(6+r()*16),"system_load":int(3+r()*5),"other_load":0},"memory":{"real_usage":int(40+r()*2),"total_real":32768000},"network":[{"device":"total","rx":int(4e6+r()*3e7),"tx":int(1e6+r()*5e6)}]})
    if n=="Storage.CGI.Storage": return s.ok({"disks":DISKS,"storagePools":[dict(id="reuse_1",device_type="shr_with_2_disk_protect",disks=[f"sata{i}" for i in range(1,8)]),dict(id="reuse_2",device_type="raid_1",disks=["sata11","sata12"]),dict(id="reuse_3",device_type="basic",disks=["nvme0n1"])],"volumes":[dict(id="volume_1",vol_path="/volume1",fs_type="btrfs",device_type="shr_with_2_disk_protect",status="normal",pool_path="reuse_1",size={"total":str(14*10**12),"used":str(77*10**11)}),dict(id="volume_2",vol_path="/volume2",fs_type="ext4",device_type="raid_1",status="normal",pool_path="reuse_2",size={"total":str(16*10**12),"used":str(148*10**11)})]})
    if n=="DSM.Network": return s.ok({"interfaces":[{"id":"eth0","mac":"00-11-32-AA-BB-CC"}]})
    if n=="Core.Package" and m=="get": assert J("additional")==["uninstall_pages"]; return s.ok({"id":q["id"],"additional":{"uninstall_pages":CAT.get("unpages")}})
    if n=="Core.Package":
        for i,e in list(PEND.items()):
            e[0]-=1
            if e[0]<=0: PEND.pop(i); PK[i][2]="stop" if CAT["off"] else e[1]
        return s.ok({"packages":[dict(id=k,name=v[0],version=v[1],additional={"status":v[2],"startable":k!="FileStation","install_type":"system" if k=="FileStation" else "","is_uninstall_pages":k=="HyperBackup","installed_info":{"path":"/volume1/@appstore/"+k}}) for k,v in PK.items()]})
    if n=="Core.Package.Server":
        if CAT["fail"]: return s.er(CAT["fail"])
        pass
        if json.loads(q.get("blloadothers","false")) and CAT.get("noother"): return s.er(117)
        return s.ok({"packages":CAT["other"] if json.loads(q.get("blloadothers","false")) else CAT["syno"],"beta_packages":[]})
    if n=="Core.Package.Setting.Volume": return s.ok({"default_vol":"/volume1"}) if CAT["vol"] else s.er(4501)
    if n=="Core.Package.Uninstallation": UNX.append(q.get("extra_values")); PLOG.append((m,J("id"))); PK.pop(J("id")); return s.ok({"message":"","worker_message":[]})
    if n=="Core.Package.Installation.Download": i=J("taskid")[len("@SYNOPKG_DOWNLOAD_"):]; return s.ok(dict(id=i,filename="/volume1/@tmp/synopkg/x/"+J("taskid"),install_type="",install_reboot=False,status="non_installed",**CAT["dl"]))
    if n=="Core.Package.Installation":
        pre="@SYNOPKG_DOWNLOAD_"; cat={x["id"]:x for x in CAT["syno"]+CAT["other"]}
        if m=="get_queue": return s.ok({"queue":[{"pkg":i} for i in PEND],"paused_pkgs":[]})
        if m=="check" and CAT.get("nocheck"): return s.er(4511)
        if m=="check": return s.ok({"volume_list":[{"mount_point":"/volume1","size_free":"8000000000000"},{"mount_point":"/volume2","size_free":"900000000000"}],"volume_path":"/volume1"})
        if m=="delete": PLOG.append((m,J("path"))); return s.ok()
        if CAT.get("busy") and (m=="upgrade" and "task_id" in q or m=="install" and "path" in q): CAT["busy"]-=1; PLOG.append(("busy",m)); return s.er(4501)
        if m=="upgrade" and "task_id" in q:
            i=J("task_id")[len(pre):]; assert i in [x["id"] for x in CAT["other"]] and J("check_codesign") is False and J("extra_values")=="{}",q; PLOG.append((m,i,J("installrunpackage")))
            if CAT["deny"]==i: return s.er(4532)
            PK[i][1]=cat[i]["version"]; return s.ok({"packageName":cat[i]["dname"],"worker_message":[]})
        if m=="upgrade":
            i=J("name"); assert J("blqinst") is True and J("volume_path")=="/volume1" and J("is_syno") is True and i not in [x["id"] for x in CAT["other"]],q; PLOG.append((m,i,J("installrunpackage")))
            if CAT["deny"]==i: return s.er(4532)
            PT[pre+i]=[0,"up"]; return s.ok({"progress":1e-05,"taskid":pre+i})
        if m=="install" and "url" in q and J("name") in [x["id"] for x in CAT["other"]] and q.get("is_syno")!="false": PLOG.append(("nosyno",J("name"))); return s.er(4501) # as DSM does
        if m=="install" and "url" in q: i=J("name"); x=cat[i]; assert J("is_syno") is (i not in [y["id"] for y in CAT["other"]]) and J("beta") is False and J("type")==x.get("type",0) and J("operation")=="install",q; assert J("url")==x["link"] and J("checksum")==x["md5"] and J("filesize")==x["size"] and J("blqinst") is False; PT[pre+i]=[0,"dl"]; PLOG.append(("download",i)); return s.ok({"progress":1e-05,"taskid":pre+i})
        if m=="install" and CAT["deny"]==J("path").split(pre)[1]: return s.er(4521)
        if m=="install": i=J("path").split(pre)[1]; assert J("check_codesign") is (i not in [x["id"] for x in CAT["other"]]) and (J("extra_values")=="{}" or CAT["dl"].get("install_pages")); EXV.append(json.loads(J("extra_values"))); RUNS.append(J("installrunpackage")); PLOG.append((m,i,J("volume_path"))); PK[i]=[cat[i]["dname"],cat[i]["version"],"running"]; return s.ok({"packageName":cat[i]["dname"],"worker_message":[]})
        if m=="status":
            k=J("task_id"); 
            if k not in PT: return s.ok(dict(finished=True,installing=False,success=False,taskid=k)) if CAT.get("false") else s.er(4500)
            p=PT[k]; p[0]+=1; i=k[len(pre):]
            if p[1]=="dl": return s.ok(dict(finished=p[0]>3,installing=False,progress=min(1,p[0]/4),success=True,taskid=k))
            if p[0]>4:
                PT.pop(k)
                if CAT["same"]!=i: PK[i][1]=cat[i]["version"]; PEND[i]=[CAT["slow"],PK[i][2]]; PK[i][2]="stop" if CAT["slow"] else PK[i][2]
            return s.ok(dict(finished=False,installing=p[0]>3,progress=min(.99,p[0]/4),success=True,taskid=k))
    if n=="Core.Package.Control": PK[J("id")[0]][2]="running" if m=="start" else "stop"; return s.ok()
    if n=="Docker.Container":
        if m=="list": return s.ok({"containers":[dict(name=k,id="id-"+k,image=v[0],status=v[1],State={"StartedAt":time.strftime("%Y-%m-%dT%H:%M:%S.12Z",time.gmtime(time.time()-12.3*86400))}) for k,v in DC.items()]})
        DC[J("name")][1]="running" if m=="start" else "exited"; return s.ok()
    if n=="Core.CurrentConnection": return s.ok({"items":[{"who":"anna","type":"HTTP/HTTPS","from":"192.168.1.44","descr":"Synology Drive Client for Windows, DESKTOP-LONGNAME","time":"2026/12/21 23:40:11"}]})
    if n=="Core.SyslogClient.Log": return s.ok({"items":[{"descr":"User [anna] from [192.168.1.44] logged in successfully via [DSM].","level":"info","time":"2026/12/21 23:40:11","who":"anna"},{"descr":"Drive 10 S.M.A.R.T. attribute warning.","level":"warning","time":"2026/12/21 03:00:02","who":"SYSTEM"}]})
    if n=="Core.QuickConnect" and q["method"]=="get": return s.ok({"enabled":True,"server_alias":"mynas"})
    if n=="Core.Upgrade.Server": return s.ok({"update":{"available":bool(NEXT[0]),"version":NEXT[0]}})
    s.er(102)
TIED=dict(on=False,of={},notls=False,bad=0) # as DSM does it: a session belongs to the address it was opened from
def serve(port,cert=None):
    v=ThreadingHTTPServer(("127.0.0.1",port),H)
    if cert: c=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); c.load_cert_chain(cert); v.socket=c.wrap_socket(v.socket,server_side=True)
    threading.Thread(target=v.serve_forever,daemon=True).start(); return v

QC={"mode":"direct","log":[]}
class Center(BaseHTTPRequestHandler):
    """QuickConnect directory: knows one NAS, "mynas"."""
    def log_message(s,*a): pass
    def do_POST(s):
        q=json.loads(s.rfile.read(int(s.headers["Content-Length"]))); QC["log"].append(q[0]["command"]); assert [x["id"] for x in q]==["dsm_portal_https","dsm_portal"]
        if q[0]["serverID"].lower()!="mynas": r=[{"command":"get_server_info","errno":4,"suberrno":1,"version":1}]*2
        else:
            port=5901 if QC["mode"]=="direct" else 1
            r=[{"command":q[0]["command"],"errno":0,"env":{"control_host":"x","relay_region":"de5"},"server":{"serverID":"0123","ddns":"127.0.0.1" if QC["mode"]!="evil" else "127.0.0.1","fqdn":"NULL","external":{"ip":"203.0.113.9"},"interface":[]},"service":{"port":port,"ext_port":0},"smartdns":{"host":"mynas.direct.quickconnect.invalid","lan":["10-0-0-1.mynas.direct.quickconnect.invalid"]}}]*2
            if QC["mode"]=="evil": r[0]["service"]["port"]=5903; r[0]["service"]["ext_port"]=0
        b=json.dumps(r).encode(); s.send_response(200); s.send_header("Content-Length",str(len(b))); s.end_headers(); s.wfile.write(b)
def center(port):
    v=ThreadingHTTPServer(("127.0.0.1",port),Center); threading.Thread(target=v.serve_forever,daemon=True).start(); return v

# ---- 5.0: copies, firewall, certificates, places. The shapes come from recorded answers of real NAS (ha-synology-backup, terraform-provider-synology-dsm).
def bkp(i,name,res="done",ago=6,nxt=18,state="backupable",status="none",**k):
    f=lambda h,s=":%S":time.strftime("%Y/%m/%d %H:%M"+s,time.localtime(time.time()+h*3600)); return dict(task_id=i,name=name,state=state,status=status,last_bkp_result=res,last_bkp_time=f(-ago),last_bkp_end_time=f(-ago),next_bkp_time=f(nxt,""),schedule={"schedule_enable":True,"schedule":{"hour":3,"min":0,"week_name":"0,1,2,3,4,5,6","repeat_hour":0}},data_enc=i==2,type="image:image_remote",**k)
SNAP={"Документы":[dict(time="GMT+03-2026.12.23-03.00.00",desc="",lock=False,schedule_snapshot=True),dict(time="GMT+03-2026.12.24-03.00.00",desc="Перед ремонтом",lock=True,schedule_snapshot=False)]}
BKP=[bkp(5,"Документы на второй NAS"),bkp(2,"Synology C2",ago=20)]; ACTS=[]
TASKS+=[dict(id=20+i,name=b["name"],app_name="Hyper Backup",action=a,enable=True,can_run=False,can_delete=True,can_edit=False,next_trigger_time="2026-12-27 05:00",owner="root",real_owner="root") for i,(b,a) in enumerate((b,a) for b in BKP for a in ("Резервное копирование на удалённый том","Проверка целостности резервной копии"))]
FWR=lambda **k:dict(dict(name="",enable=True,log=False,policy="allow",port_group="all",ports="all",port_direction="destination",protocol="all",source_ip="all",source_ip_group="all"),**k)
FW={"on":True,"name":"default","odd":False,"p":{"name":"default","global":{"policy":"none","rules":[FWR(name="Дом",source_ip="192.168.1.0/24",source_ip_group="netmask"),FWR(name="Polka",port_group="custom",ports="5001",protocol="tcp"),FWR(name="Общие папки",port_group="service",ports="cifs,afp",protocol="tcp")]},"eth0":{"policy":"drop","rules":[]},"pppoe":{"policy":"allow","rules":[]}}}
import copy
FKEYS={"name","enable","log","policy","port_group","ports","port_direction","protocol","source_ip","source_ip_group"}
X5=["SYNO.SDS.Backup.Client.Common.Log","SYNO.Backup.Task","SYNO.Backup.Target","SYNO.Core.Share.Snapshot","SYNO.Core.Security.Firewall","SYNO.Core.Security.Firewall.Profile","SYNO.Core.Security.Firewall.Rules.Serv","SYNO.Core.Security.Firewall.Profile.Apply","SYNO.Core.Certificate.LetsEncrypt","SYNO.Core.DDNS.Record"]
for x in X5:
    if x not in EXTRA: EXTRA.append(x)
JSONF|={x for x in X5 if "Firewall" in x or "LetsEnc" in x}
old_extra=extra
def extra(s,q,a,m):
    if a not in X5: return old_extra(s,q,a,m)
    J=lambda k:json.loads(q[k]); n=a[5:]
    if n=="SDS.Backup.Client.Common.Log": return s.ok({"log_list":[dict(time="2026/12/24 03:13:37",level="info",user="SYSTEM",event="["+q["filter_keyword"].strip('"')+"] Backup task finished successfully."),dict(time="2026/12/23 03:00:12",level="err",user="SYSTEM",event="Failed to connect to the destination.")],"total":2})
    if n=="Backup.Task":
        if m=="list": assert "last_bkp_result" in J("additional"); return s.ok({"task_list":BKP,"is_restoring":False})
        if m=="delete": assert J("is_remove_data") is False; ACTS.append((m,J("task_id_list"))); BKP[:]=[x for x in BKP if x["task_id"] not in J("task_id_list")]; return s.ok()
        t=next(x for x in BKP if x["task_id"]==J("task_id"))
        if m=="get": return s.ok(dict(t,source={"share_list":{"Документы":{},"photo":{}},"folder_list":[],"app_name_list":["Hyper Backup"]}))
        if m=="suspend": ACTS.append((m,t["task_id"])); t["status"]="none"; t["last_bkp_result"]="suspend"; return s.ok()
        if m in("resume","discard"): ACTS.append((m,t["task_id"])); t["status"]="backup" if m=="resume" else "none"; t["last_bkp_result"]="done" if m=="resume" else "cancel"; return s.ok()
        if m=="status": assert q["blOnline"]=="false"; return s.ok(dict(t,last_bkp_success_time=bkp(0,"",ago=54)["last_bkp_time"] if t["last_bkp_result"]!="done" else t["last_bkp_time"],last_bkp_error="Destination is full" if t["last_bkp_result"]=="failed" else "",**({"progress":dict(progress=7,show_progress=True,step="data_backup")} if t["status"]!="none" or t["state"]=="error_detect" else {})))
        ACTS.append((m,t["task_id"])); t["status"]="backup" if m=="backup" else "none"; return s.ok()
    if n=="Backup.Target":
        if m in("error_detect","error_detect_cancel"):
            t=next(x for x in BKP if x["task_id"]==J("task_id")); assert m!="error_detect" or (J("sessId") is None and J("detect_data") is True); ACTS.append((m,t["task_id"])); t["status"]="detect" if m=="error_detect" else "none"; return s.ok()
        return s.ok({"is_online":True,"used_size":1057021592})
    if n=="Backup.Target" and m!="get" and False: pass
    if n=="Core.Share.Snapshot": # version 1 hides the snapshots, as on real NAS
        nm=q["name"].strip('"'); l=SNAP.setdefault(nm,[])
        if m=="create": assert "desc" in J("snapinfo"); t=time.strftime("GMT+00-%Y.%m.%d-%H.%M.%S",time.gmtime()); l.append(dict(time=t,desc=J("snapinfo")["desc"],lock=False,schedule_snapshot=False)); return s.ok(t)
        if m=="get_schedule": return s.ok({"enable_snapshot_schedule":nm==SH[0]["name"],"schedule":{"hour":3,"min":0,"next_trigger_time":"2026-12-26 03:00"},"task_id":-1})
        return s.ok({"snapshots":l if int(q["version"])>1 else [],"total":len(l) if int(q["version"])>1 else 0})
    if False: return s.ok({"snapshots":[{"time":"GMT+03-2026.12.23-03.00.00"},{"time":"GMT+03-2026.12.24-03.00.00"}],"total":2} if q["name"]==SH[0]["name"] else {"snapshots":[],"total":0})
    if n=="Core.Security.Firewall":
        if m=="set": FW["on"]=J("enable_firewall"); assert J("profile_name")==FW["name"]; return s.ok()
        return s.ok({"enable_firewall":FW["on"],"profile_name":FW["name"]})
    if n=="Core.Security.Firewall.Rules.Serv":
        assert m=="list"; return s.ok({"services":[dict(service_id=i,display_name=t,port_info=[dict(port_id="445",status="allow")]) for i,t in (("cifs","SMB"),("afp","AFP"),("mail_imaps","MailPlus Server (IMAPS)"),("qbittorrent","qBittorrent"))]} if not FW.get("nolist") else {"x":1})
    if n=="Core.Security.Firewall.Profile":
        if m=="get": assert J("name")=="default"; return s.ok({"name":"default","rules":[],"adapterPolicyMap":{}} if FW["odd"] else FW["p"])
        p=J("profile"); assert p["name"]=="default" and J("profile_applying") is False
        for k,v in p.items():
            if k!="name":
                assert v["policy"] in("none","allow","drop") and set(v)=={"policy","rules"}
                for r in v["rules"]: assert set(r)==FKEYS and all(isinstance(r[x],bool) for x in("enable","log")) and all(isinstance(r[x],str) for x in FKEYS-{"enable","log"}) and r["policy"] in("allow","drop"),r
        FW["new"]=copy.deepcopy(p); return s.ok()
    if n.endswith("Profile.Apply"):
        ACTS.append(("fw-"+m,0))
        if m=="start": assert J("name")=="default"; FW["k"]=0; return s.ok({"task_id":"t9"})
        if m=="status": FW["k"]+=1; assert J("task_id")=="t9"; return s.ok({"finish":True,"success":True}) if FW["k"]>1 else s.ok({"finish":False})
        FW["p"]=FW["new"]; FW["on"]=True; return s.ok()
    if n=="Core.Certificate.LetsEncrypt":
        if "bad" in J("domain_name"): return s.er(5503)
        ACTS.append(("le",J("domain_name"),J("email"))); CE.append(dict(id="le",desc=J("desc"),is_default=False,services=[],subject=dict(common_name=J("domain_name").split(";")[0],sub_alt_name=J("domain_name").split(";")),issuer=dict(organization="Let's Encrypt"),valid_till="Mar 24 09:44:00 2027 GMT")); return s.ok()
    return s.ok({"records":[{"hostname":"nas.example.ru","provider":"Synology","ip":"203.0.113.9","status":"service_ddns_normal"}]})
def places(): # every third photo has coordinates
    r=random.Random(7); C=[(55.75,37.62),(56.42,40.45),(59.94,30.31),(43.6,39.72),(41.01,28.97)]
    for i,p in enumerate(PHOTOS):
        if i%3==0: a,b=C[r.randrange(5)] if i%9 else C[0]; p["additional"]=dict(p["additional"],gps={"latitude":a+r.gauss(0,.05),"longitude":b+r.gauss(0,.08)})
places()

# ---- 6.0: images, projects, sign-ins, folders of Photos
IMGS=[dict(id="sha:old",repository="jellyfin/jellyfin",tags=["latest"],upgradable=True,size=9e8),dict(id="sha:pg",repository="postgres",tags=["16"],upgradable=False,size=4e8)]; PULL={"n":0}; DK=[]
PLUG={}
EXTRA+=["SYNO.Core.ExternalDevice.Storage.USB"]; X6=["SYNO.Docker.Image","SYNO.Docker.Project","SYNO.Foto.Browse.Folder","SYNO.FotoTeam.Browse.Folder"]
EXTRA+=X6
VM=[dict(guest_id="g1",guest_name="Windows 11",status="running",vcpu_num=4,vram_size=8192,autorun=2,description="Для банка",storage_name="NAS - Storage 1",vdisks=[dict(vdisk_size=65536)],vnics=[dict(mac="02:11:32:aa:bb:cc",network_name="Default VM Network")]),dict(guest_id="g2",guest_name="Debian",status="shutdown",vcpu_num=2,vram_size=2048,autorun=0,description="")]
TDET={}; EVT={}; CONFG=dict(enable_output=False,output_path="",type="esynoscheduler"); PWOK=["p&ss=ё"]
def task_put(s,q,m):
    J=lambda k:json.loads(q[k]); S=lambda k:J(k) if q[k][:1]=='"' else q[k]
    if S("owner")=="root" and S("SynoConfirmPWToken" if "SynoConfirmPWToken" in q else "owner")!="tok": return s.er(105)
    i=J("id") if m=="set" else 100+len(TDET); d=dict(id=i,name=S("name"),owner=S("owner"),real_owner=S("owner"),enable=J("enable"),schedule=J("schedule"),extra=J("extra"),type="script",action="Run: "+J("extra")["script"]); assert isinstance(d["schedule"]["monthly_week"],list) and "version" not in d["schedule"]; TDET[i]=d
    row=dict(id=i,name=d["name"],action=d["action"],enable=d["enable"],can_run=True,can_delete=True,can_edit=True,next_trigger_time="2026-12-30 03:00",owner=d["owner"],real_owner=d["owner"],type="script")
    if m=="set": TASKS[:]=[row if t["id"]==i else t for t in TASKS]
    else: TASKS.append(row)
    return s.ok({"id":i})
def sched(s,q,a,m):
    J=lambda k:json.loads(q[k]); S=lambda k:J(k) if q[k][:1]=='"' else q[k]
    if a.endswith("PasswordConfirm"): return s.ok({"SynoConfirmPWToken":"tok"}) if S("password") in PWOK else s.er(400)
    if "TaskScheduler" in a: return task_put(s,q,m) if S("SynoConfirmPWToken")=="tok" else s.er(105)
    if m=="config_get": return s.ok(CONFG)
    if m=="config_set": CONFG.update(enable_output=J("enable_output"),output_path=S("output_path")); return s.ok()
    n=S("task_name")
    if m in("create","set"):
        if a.endswith(".Root")!=("0" in J("owner")) or S("SynoConfirmPWToken")!="tok": return s.er(105)
        EVT[n]=dict(task_name=n,owner=J("owner"),event=S("event"),enable=J("enable"),operation=S("operation"),operation_type="script",depend_on_task="",notify_enable=J("notify_enable"),notify_mail="",notify_if_error=False); return s.ok()
    if m=="get": return s.ok(EVT[n])
    if m=="set_enable": EVT[n]["enable"]=J("enable"); return s.ok()
    if m=="delete": EVT.pop(n); return s.ok()
    if m=="result_list": return s.ok([dict(result_id=5,event_fire_time="2026-12-28 10:00:00",exit_info=dict(exit_code=0,exit_type="normal"))])
    if m=="result_get_file": return s.ok({"script_in":"x","script_out":"готово"})
    ACTS.append((m,n)); return s.ok()
XS=["SYNO.Core.TaskScheduler.Root","SYNO.Core.EventScheduler","SYNO.Core.EventScheduler.Root","SYNO.Core.User.PasswordConfirm"]; EXTRA+=XS; oldS=extra
def extra(s,q,a,m): return sched(s,q,a,m) if a in XS else oldS(s,q,a,m)
X7=["SYNO.Virtualization.API.Guest","SYNO.Virtualization.API.Guest.Action"]; EXTRA+=X7+["SYNO.Virtualization.Guest","SYNO.Core.AppPriv.App","SYNO.Core.AppPriv.Rule"]; old7=extra; VMON=[True]; VMIN=[True]
APPS=[dict(app_id="SYNO.FTP",name="FTP",grant_type=["local","ldap","domain"],isInternal=True,service_type="service",supportIP=True),dict(app_id="SYNO.SDS.App.FileStation3.Instance",name="File Station",grant_type=["local"],supportIP=False),dict(app_id="SYNO.Desktop",name="DSM",grant_type=["local"],supportIP=True),dict(app_id="SYNO.SDS.DirectoryOnly",name="Directory only",grant_type=["ldap"],supportIP=True)]
RULES=[dict(entity_type="everyone",entity_name="everyone",app_id="SYNO.FTP",allow_ip=["0.0.0.0"],deny_ip=[]),dict(entity_type="group",entity_name="administrators",app_id="SYNO.Desktop",allow_ip=["0.0.0.0"],deny_ip=[])]
def priv(s,q,a,m):
    st=lambda k:json.loads(q[k]) if q[k][:1] in "\"[{" else q[k]
    if a.endswith("App"): return s.ok({"applications":APPS,"offset":0,"total":len(APPS)})
    if m=="list": return s.ok({"rules":[r for r in RULES if r["app_id"]==st("app_id")]}) if "app_id" in q else s.er(3400)
    same=lambda x,y:all(x[k]==y[k] for k in("entity_type","entity_name","app_id"))
    for n in st("rules"):
        RULES[:]=[r for r in RULES if not same(r,n)]
        if m=="set": assert isinstance(n["allow_ip"],list) and isinstance(n["deny_ip"],list); RULES.append(n)
    return s.ok()
def extra(s,q,a,m):
    if a.startswith("SYNO.Core.AppPriv"): return priv(s,q,a,m)
    if a=="SYNO.Virtualization.Guest": return s.ok({"guests":[dict(guest_id="g1",name="Windows 11",host_ip="192.168.1.10",ip="192.168.1.77, fe80::1",vnics=[{"mac":"02:11:32:aa:bb:cc"}]),dict(guest_id="g2",name="Debian",ip="")]}) if VMON[0] and VMIN[0] else s.er(103)
    if a not in X7: return old7(s,q,a,m)
    if not VMON[0]: return s.er(102)
    if a.endswith("Guest"): return s.ok({"guests":VM})
    v=[x for x in VM if x["guest_id"]==q["guest_id"].strip('"')][0]; ACTS.append((m,v["guest_id"])); v["status"]="running" if m=="poweron" else "shutdown"; return s.ok()
old6=extra
def extra(s,q,a,m):
    n=a[5:]
    if n=="Docker.Image":
        if m=="pull_start": assert (q["repository"],q["tag"]) in(("jellyfin/jellyfin","latest"),("postgres","16")),q; PULL["n"]=1 if "jelly" in q["repository"] else 0; return s.ok({"task_id":"SYNO_DOCKER_IMAGE_PULL1"})
        if PULL["n"]: PULL["n"]+=1
        if PULL["n"]>3: IMGS[0].update(id="sha:new",upgradable=False)
        return s.ok({"images":IMGS,"total":len(IMGS)})
    if n=="Docker.Project":
        if m=="get": return s.ok({"id":"p1","name":"media","share_path":"/docker/media","content":COMP[0]})
        if m=="update": COMP[0]=q["content"] if q["content"][0]!='"' else json.loads(q["content"]); DK.append(("update",COMP[0])); return s.ok()
        if m=="build_stream" and "broken" in COMP[0]: DK.append(("build","p1")); return s.out(b"Error response from daemon: Bind mount failed: '/volume1/docker/x' does not exist\nExit Code: 1\n","text/plain")
        if m=="build_stream": DK.append(("build",json.loads(q["id"]))); return s.out(b" Container web Recreated\nExit Code: 0\n","text/plain")
        return s.ok({"p1":{"id":"p1","name":"media","containerIds":["id-"+PROJ[0]] if PROJ[0] else [],"status":"RUNNING"}})
    if n=="Docker.Container" and CP and conts(s,m,q): return
    if n=="Docker.Container" and m=="get": return s.ok({"details":{},"profile":{"name":q["name"],"port_bindings":[{"container_port":8096,"host_port":8096,"type":"tcp"},{"container_port":1900,"host_port":1900,"type":"udp"}]}})
    if n=="Docker.Container" and m in("stop","start","delete"):
        DK.append((m,json.loads(q["name"]),q.get("preserve_profile")))
        if m=="delete": assert q["preserve_profile"]=="true" and q["force"]=="false"; return s.ok()
    if n=="Core.DSMNotify": assert q["action"]=='"load"',q; return s.ok({"items":NOTES or [dict(time=int(now-900),level="NOTIFICATION_WARN",title="IPBlocked",className="SYNO.SDS.MailPlusServer.Instance",isEncoded=False,msg=['{"%IP%":"186.239.41.74","%HOSTNAME%":"SA6400","%APP%":"MailPlus Server","DESKTOP_NOTIFY_CLASSNAME":"x"}']),dict(time=int(now-9000),level="NOTIFICATION_INFO",title="UPSConnected",className="",msg=['{"%HOSTNAME%":"SA6400"}']),dict(time=int(now-99000),level="NOTIFICATION_ERROR",title="VolLow",className="",msg=['{"%VOL%":"%_V% 1","%_V%":"dsm:volume:volume","%HOSTNAME%":"<b>SA</b>"}']),dict(time=int(now-199000),level="NOTIFICATION_INFO",title="Скрипт отработал",className="",msg=["Скопировано 5 файлов"])]})
    if n=="Core.DSMNotify.Strings":
        p=json.loads(q["pkgName"]); return s.ok({"UPSConnected":dict(title="x",msg="ИБП подключен к %HOSTNAME%",level="i"),"VolLow":dict(title="x",msg="%VOL% на %HOSTNAME%: мало места. %PRE_APP_LINK%Открыть%POST_APP_LINK%<br>",level="e")} if p=="dsm" and "rus" in q["lang"] else {"IPBlocked":dict(title="x",msg="IP-адрес [%IP%] заблокирован на %HOSTNAME% через %APP%",level="w")} if p=="SynologyPhotos" else {})
    if n=="Core.SyslogClient.Log" and q.get("logtype")=="connection": return s.ok({"items":[{"time":"2026/12/25 00:01:00","descr":"User [anna] from [192.168.1.44] signed in to [DSM] successfully via [password].","level":"info","who":"anna"},{"time":"2026/12/24 23:00:00","descr":"User [admin] from [203.0.113.7] failed to sign in to [DSM] via [password] due to authorization failure.","level":"warn","who":"admin"}],"total":2})
    if n.endswith("Browse.Folder"): assert json.loads(q["id"])==1; return s.ok({"folder":{"id":1,"name":"/Camera","parent":0}})
    return old6(s,q,a,m)
PROJ=[""]
COMP=["services:\n  web:\n    image: nginx\n"]
CP={} # name: [profile, HostConfig, mounts]; filled by the test of container settings
CF={"make":"","run":"","lose":False,"soft":False}

# ---- 8.9: Surveillance Station, only where a test asks for it
import mock_cam
class CamS:
    def __init__(s,h): s.h=h
    def ok(s,d=None): s.h.out(json.dumps({"success":True,"data":{} if d is None else d}).encode())
    def er(s,c): s.h.er(c)
    def out(s,b,t,h={}): s.h.out(b,t,h)
oldc=extra
def cams_on(): EXTRA.extend(mock_cam.APIS)
def extra(s,q,a,m):
    if not a.startswith(mock_cam.A): return oldc(s,q,a,m)
    return mock_cam.handle(CamS(s),q,a[len(mock_cam.A):],m)
