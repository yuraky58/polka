import subprocess,sys,os; sys.path.insert(0,'test'); import mock_dsm as M, mock_arc as K, mock_rr as RR
subprocess.run("openssl req -x509 -newkey rsa:2048 -nodes -keyout /tmp/k.pem -out /tmp/c.pem -days 9 -subj /CN=synology 2>/dev/null; cat /tmp/k.pem /tmp/c.pem > /tmp/kc.pem",shell=True,check=True)
subprocess.run("openssl req -x509 -newkey rsa:2048 -nodes -keyout /tmp/k2.pem -out /tmp/c2.pem -days 9 -subj /CN=x 2>/dev/null; cat /tmp/k2.pem /tmp/c2.pem > /tmp/kc2.pem; openssl req -x509 -newkey rsa:2048 -nodes -keyout /tmp/k3.pem -out /tmp/c3.pem -days 9 -subj /CN=nas.example -addext subjectAltName=DNS:nas.example 2>/dev/null; cat /tmp/k3.pem /tmp/c3.pem > /tmp/kc3.pem; rm -f /tmp/ts.p12; keytool -importcert -noprompt -alias a -file /tmp/c3.pem -keystore /tmp/ts.p12 -storepass changeit 2>/dev/null",shell=True,check=True)
M.serve(5901,'/tmp/kc.pem'); M.center(5908); K.hub(5910); K.tele(5912,5911); K.castv(5914,5913,'/tmp/kc.pem'); M.serve(5907,'/tmp/kc.pem').tunnel=True; M.serve(5900); M.serve(5903,'/tmp/kc2.pem'); M.serve(5904,'/tmp/kc3.pem'); lan=M.serve(5905); lan.RequestHandlerClass=type('One',(M.H,),{'protocol_version':'HTTP/1.0'}) # no kept-alive connections survive the shutdown
import http.server,threading
class Stop(http.server.BaseHTTPRequestHandler):
    def log_message(s,*a): pass
    def do_GET(s): lan.shutdown(); lan.server_close(); s.send_response(200); s.send_header('Content-Length','1'); s.end_headers(); s.wfile.write(b'1')
class Mode(http.server.BaseHTTPRequestHandler):
    def log_message(s,*a): pass
    def do_GET(s):
        if s.path.startswith('/slice'):
            import json; from urllib.parse import parse_qsl; q=dict(parse_qsl(s.path.split('?')[1]))
            for k in q: M.SLICE[k]=M.SLICE['n']+int(q[k]) if k in('cut','mute') else 0 if k=='got' else int(q[k]) if k=='taken' else q[k]
            b=json.dumps({k:M.SLICE[k] for k in('n','got')}).encode(); s.send_response(200); s.send_header('Content-Length',str(len(b))); s.end_headers(); s.wfile.write(b); return
        if s.path.startswith('/tied'):
            import json; from urllib.parse import parse_qsl; q=dict(parse_qsl(s.path.partition('?')[2])); [M.TIED.__setitem__(k,q[k]=='1') for k in q if k in('on','notls')]
            if 'forget' in q: M.TIED['of'].clear()
            b=json.dumps({'bad':M.TIED['bad'],'logins':len(M.LOGINS)}).encode(); M.TIED['bad']=0; M.LOGINS.clear(); s.send_response(200); s.send_header('Content-Length',str(len(b))); s.end_headers(); s.wfile.write(b); return
        if s.path in('/logins','/expire','/down','/up'):
            import json
            if s.path=='/expire': M.SID['ok']=None
            if s.path in('/down','/up'): M.ASLEEP[0]=s.path=='/down'
            b=json.dumps({'at':list(M.LOGINS)}).encode(); M.LOGINS.clear(); s.send_response(200); s.send_header('Content-Length',str(len(b))); s.end_headers(); s.wfile.write(b); return
        if s.path=='/moved': M.SID['moved']=M.SID['ok']
        elif s.path in('/relay','/direct'): M.QC['mode']=s.path[1:]
        else: M.PING[0]='9999'
        s.send_response(200); s.send_header('Content-Length','0'); s.end_headers()
threading.Thread(target=http.server.HTTPServer(('127.0.0.1',5909),Mode).serve_forever,daemon=True).start()
threading.Thread(target=http.server.HTTPServer(('127.0.0.1',5906),Stop).serve_forever,daemon=True).start()
j="/usr/share/java/json-android.jar:lib/jsch.jar"
# a real sshd for the terminal; it needs root and a throwaway user
subprocess.run("id polkatest >/dev/null 2>&1 || useradd -m -s /bin/bash polkatest; echo 'polkatest:Pa ss-1' | chpasswd; mkdir -p /run/sshd; ssh-keygen -A >/dev/null; /usr/sbin/sshd -p 2222 -o ListenAddress=127.0.0.1 -o PasswordAuthentication=yes -o UsePAM=no -o PidFile=/tmp/sshd.pid",shell=True,check=True)
MODES={2301:"KexAlgorithms=curve25519-sha256 -o Ciphers=aes256-gcm@openssh.com -o HostKeyAlgorithms=ssh-ed25519",2302:"KexAlgorithms=curve25519-sha256@libssh.org -o Ciphers=aes256-ctr -o MACs=hmac-sha2-512-etm@openssh.com -o HostKeyAlgorithms=rsa-sha2-512",2303:"KexAlgorithms=diffie-hellman-group14-sha256 -o Ciphers=aes128-ctr -o MACs=hmac-sha2-256 -o HostKeyAlgorithms=ssh-rsa",2304:"KexAlgorithms=sntrup761x25519-sha512@openssh.com",2305:"KexAlgorithms=diffie-hellman-group16-sha512 -o HostKeyAlgorithms=ecdsa-sha2-nistp256,ssh-ed25519 -o KbdInteractiveAuthentication=yes"}
for p_,o_ in MODES.items(): subprocess.run(f"/usr/sbin/sshd -p {p_} -o ListenAddress=127.0.0.1 -o PasswordAuthentication=yes -o UsePAM=no -o PidFile=/tmp/sshd{p_}.pid -o {o_}",shell=True,check=True)
import socket
drop=socket.socket(); drop.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); drop.bind(('127.0.0.1',2306)); drop.listen(5)
def hang():
    while True: drop.accept()[0].close()
threading.Thread(target=hang,daemon=True).start()
FP=subprocess.run("ssh-keygen -lf /etc/ssh/ssh_host_ecdsa_key.pub",shell=True,capture_output=True,text=True).stdout.split()[1]; r=lambda c:subprocess.run(c,shell=True,capture_output=True,text=True)
_r=r
def r(*a,**k): # a test that does not compile must not look like one that was not there
    x=_r(*a,**k); [print("FAIL does not compile: "+l) for l in [l for l in str(getattr(x,"stderr","") or "").splitlines() if ".java:" in l and "error:" in l][:3]]; return x
x=r(f"rm -rf /tmp/tc; mkdir -p /tmp/tc && javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/tc src/ru/polka/nas/Say.java src/ru/polka/nas/Syno.java src/ru/polka/nas/Immich.java src/ru/polka/nas/Near.java src/ru/polka/nas/Errors.java src/ru/polka/nas/Stream.java src/ru/polka/nas/Lan.java src/ru/polka/nas/Thumbs.java src/ru/polka/nas/Mix.java src/ru/polka/nas/Dirs.java src/ru/polka/nas/Ssh.java src/ru/polka/nas/Own.java src/ru/polka/nas/Curve.java src/ru/polka/nas/Health.java src/ru/polka/nas/RangeReader.java src/ru/polka/nas/Mirror.java src/ru/polka/nas/Scan.java src/ru/polka/nas/Twin.java src/ru/polka/nas/Quick.java src/ru/polka/nas/Copies.java src/ru/polka/nas/Text.java src/ru/polka/nas/Tiles.java src/ru/polka/nas/Arc.java src/ru/polka/nas/Rr.java src/ru/polka/nas/Guard.java src/ru/polka/nas/Past.java src/ru/polka/nas/Pair.java src/ru/polka/nas/NasSide.java src/ru/polka/nas/Dlna.java src/ru/polka/nas/Cast.java src/ru/polka/nas/Slices.java src/ru/polka/nas/Throttle.java test/ru/polka/nas/ResumeTest.java test/ru/polka/nas/LinkTest.java test/ru/polka/nas/TiedTest.java test/ru/polka/nas/PlusTest.java test/ru/polka/nas/RrTest.java test/ru/polka/nas/SynoTest.java test/ru/polka/nas/AuditTest.java test/ru/polka/nas/SshTest.java"); print("\n".join(l for l in (x.stderr+x.stdout).splitlines() if 'Picked' not in l))
x=r(f"JAVA_TOOL_OPTIONS= java -Djava.awt.headless=true -Djavax.net.ssl.trustStore=/tmp/ts.p12 -Djavax.net.ssl.trustStorePassword=changeit -Dhttp.nonProxyHosts=127.0.0.1 -cp {j}:/tmp/tc ru.polka.nas.SynoTest https://127.0.0.1:5901 http://127.0.0.1:5900 {FP}"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if 'Picked' not in l))

x=r(f"JAVA_TOOL_OPTIONS= java -Dhttp.nonProxyHosts='127.0.0.1|localhost' -cp {j}:/tmp/tc ru.polka.nas.RrTest https://127.0.0.1:5901 http://127.0.0.1:5910 {'real' if os.environ.get('RR_REAL') else ''}"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if 'Picked' not in l)); print("PASS" if os.environ.get("RR_REAL") or "sn: SECRETSN" in RR.R["conf"] and "mac1: 00aabbccddee" in RR.R["conf"] else "FAIL","rr: the rest of the settings is untouched")
FR,FE=[subprocess.run(f"ssh-keygen -lf /etc/ssh/ssh_host_{k}_key.pub",shell=True,capture_output=True,text=True).stdout.split()[1] for k in ("rsa","ed25519")]
x=r(f"JAVA_TOOL_OPTIONS= java -Dhttp.nonProxyHosts='127.0.0.1|localhost' -cp {j}:/tmp/tc ru.polka.nas.SshTest {FP} {FR} {FE} http://127.0.0.1:5900"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if 'Picked' not in l))
x=r(f"JAVA_TOOL_OPTIONS= java -Dhttp.nonProxyHosts='127.0.0.1|localhost' -cp {j}:/tmp/tc ru.polka.nas.AuditTest"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if 'Picked' not in l))
print("PASS" if [u for u in M.UP if u[0].startswith("IMG_7")]==[("IMG_7.jpg",100),("IMG_7_1.jpg",200)] else "FAIL","both pictures with one name are on the NAS",M.UP[-3:])
print("PASS" if len(M.TORR)==1 and M.TORR[0][0]=="file" and len(M.TORR[0][1])==40000 and M.FILESIN[0][0]["ref"]=="REF=" and M.FILESIN[0][1][0]==M.FILESIN[0][0]["name"] else "FAIL","files arrive whole under the right names")
C=getattr(M,"CERTIN",{}); print("PASS" if (C.get("key"),C.get("cert"),C.get("id"),C.get("as_default"))==(b"KEY",b"CERT",b"aa",b"true") and C.get("desc","").decode()=="Мой" and "inter_cert" not in C else "FAIL","certificate parts arrive intact")
subprocess.run("echo 'polkatest ALL=(ALL) ALL' > /etc/sudoers.d/polkatest; chmod 440 /etc/sudoers.d/polkatest",shell=True); K.TV["err"]=1
x=r(f"JAVA_TOOL_OPTIONS= java -Dhttp.nonProxyHosts='127.0.0.1|localhost' -cp {j}:/tmp/tc ru.polka.nas.PlusTest https://127.0.0.1:5901 http://127.0.0.1:5910 {FP} {'/tmp/arc/c.zip' if os.path.exists('/tmp/arc/c.zip') else ''}"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if 'Picked' not in l))
g=[x for x in K.CASTGOT if x[1]!='PONG' and x[1]!='PING']; print('PASS' if [x[1] for x in g if x[0] not in('file','end')]==['CONNECT','LAUNCH','CONNECT','LOAD','LOAD']+['CONNECT','LAUNCH','CONNECT','LOAD','STOP']+['CONNECT','LAUNCH','CONNECT','LOAD'] or print(g) else 'FAIL','Google Cast: the order of the talk'); print('PASS' if [x for x in g if x[0]=='file'][0]==('file',b'0123456789','image/jpeg','Дача') and any(x[1]=='PONG' for x in K.CASTGOT) else 'FAIL','the TV got the picture, and an answer to its heartbeat'); t=K.TV["got"]; print("PASS" if [a for a,_ in t]==["SetAVTransportURI","Play"] and t[0][1][1:]==(206,b"2345","image/jpeg",'Дача <1> & "лето"') else "FAIL","the TV got the picture, a piece of it and the title",t); os.remove('/etc/sudoers.d/polkatest')
subprocess.run("kill $(cat /tmp/sshd.pid /tmp/sshd23*.pid)",shell=True)
x=r(f"rm -rf /tmp/tsay; mkdir /tmp/tsay; javac -nowarn -encoding UTF-8 -d /tmp/tsay src/ru/polka/nas/Say.java test/ru/polka/nas/SayTest.java && JAVA_TOOL_OPTIONS= java -Dstdout.encoding=UTF-8 -cp /tmp/tsay ru.polka.nas.SayTest"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if 'Picked' not in l)); print("" if x.returncode==0 else "FAIL languages: the run did not reach its end")
x=r(f"rm -rf /tmp/tkp; mkdir /tmp/tkp; javac -nowarn -encoding UTF-8 -cp {j}:/tmp/tc -d /tmp/tkp src/ru/polka/nas/Keep.java test/ru/polka/nas/KeepTest.java && JAVA_TOOL_OPTIONS= java -cp {j}:/tmp/tc:/tmp/tkp ru.polka.nas.KeepTest"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if 'Picked' not in l)); print("" if x.returncode==0 else "FAIL copies of lent files: the run did not reach its end")
x=r(f"JAVA_TOOL_OPTIONS= java -Dhttp.nonProxyHosts='127.0.0.1|localhost' -cp {j}:/tmp/tc ru.polka.nas.ResumeTest http://127.0.0.1:5900 http://127.0.0.1:5909"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if 'Picked' not in l))
x=r(f"JAVA_TOOL_OPTIONS= java -Dhttp.nonProxyHosts='127.0.0.1|localhost' -cp {j}:/tmp/tc ru.polka.nas.LinkTest http://127.0.0.1:5909 && java -Dhttp.nonProxyHosts='127.0.0.1|localhost' -cp {j}:/tmp/tc ru.polka.nas.TiedTest http://127.0.0.1:5909"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if 'Picked' not in l))
x=r("mkdir -p /tmp/ta && javac -encoding UTF-8 -d /tmp/ta src/ru/polka/nas/Say.java src/ru/polka/nas/Tally.java test/ru/polka/nas/TallyTest.java && JAVA_TOOL_OPTIONS= java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp /tmp/ta ru.polka.nas.TallyTest"); print(x.stdout, "\n".join(l for l in x.stderr.splitlines() if "Picked" not in l))
x=r("javac -encoding UTF-8 -d /tmp/ta src/ru/polka/nas/Feed.java test/ru/polka/nas/FeedTest.java && JAVA_TOOL_OPTIONS= java -cp /tmp/ta ru.polka.nas.FeedTest"); print(x.stdout, "\n".join(l for l in x.stderr.splitlines() if "Picked" not in l))
import mock_qbit as QB; QB.serve(5951,False); QB.serve(5952,True)
x=r(f"rm -rf /tmp/tq; mkdir /tmp/tq; javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/tq "+" ".join("src/ru/polka/nas/"+k+".java" for k in "Qbit Near Syno Rr Immich Near Quick Throttle Errors Stream Say".split())+f" test/ru/polka/nas/QbitTest.java && JAVA_TOOL_OPTIONS= java -Dhttp.nonProxyHosts='127.0.0.1|localhost' -cp {j}:/tmp/tq ru.polka.nas.QbitTest http://127.0.0.1:5951 http://127.0.0.1:5952 http://127.0.0.1:5900"); print(x.stdout, "\n".join(l for l in x.stderr.splitlines() if "Picked" not in l and "Note" not in l))
x=r(f"rm -rf /tmp/tsf; mkdir /tmp/tsf; javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/tsf "+" ".join("src/ru/polka/nas/"+k+".java" for k in "Qbit Near Syno Rr Immich Near Quick Throttle Errors Stream Mirror Say".split())+f" test/ru/polka/nas/SafeTest.java && JAVA_TOOL_OPTIONS= java -Dhttp.nonProxyHosts='127.0.0.1|localhost' -cp {j}:/tmp/tsf ru.polka.nas.SafeTest http://127.0.0.1:5951 http://127.0.0.1:5900"); print(x.stdout, "\n".join(l for l in x.stderr.splitlines() if "Picked" not in l and "Note" not in l))
import mock_arr as AR; AR.serve(5961,"sonarr","/tv"); AR.serve(5962,"seerr"); AR.serve(5963,"sonarr",W=dict(AR.world("sonarr"),html=True)); TW=AR.serve(5964,"torr"); TW["login"]="user:p:w"
x=r(f"rm -rf /tmp/tar1; mkdir /tmp/tar1; javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/tar1 "+" ".join("src/ru/polka/nas/"+k+".java" for k in "Arr Near Syno Rr Immich Near Quick Throttle Errors Stream Say".split())+f" test/ru/polka/nas/ArrTest.java && JAVA_TOOL_OPTIONS= java -Dhttp.nonProxyHosts='127.0.0.1|localhost|10.*' -cp {j}:/tmp/tar1 ru.polka.nas.ArrTest http://127.0.0.1:5961/tv http://127.0.0.1:5962 http://127.0.0.1:5963 http://127.0.0.1:5900 http://127.0.0.1:5964"); print(x.stdout, "\n".join(l for l in x.stderr.splitlines() if "Picked" not in l and "Note" not in l))
x=r(f"mkdir -p /tmp/tsl; javac -encoding UTF-8 -d /tmp/tsl src/ru/polka/nas/Slice.java test/ru/polka/nas/SliceTest.java && JAVA_TOOL_OPTIONS= java -cp /tmp/tsl ru.polka.nas.SliceTest"); print(x.stdout, "\n".join(l for l in x.stderr.splitlines() if "Picked" not in l))
x=r(f"mkdir -p /tmp/tlt; javac -encoding UTF-8 -cp {j} -d /tmp/tlt src/ru/polka/nas/Late.java test/ru/polka/nas/LateTest.java && JAVA_TOOL_OPTIONS= java -cp {j}:/tmp/tlt ru.polka.nas.LateTest"); print(x.stdout, "\n".join(l for l in x.stderr.splitlines() if "Picked" not in l))
x=r(f"mkdir -p /tmp/tnt; javac -encoding UTF-8 -cp {j} -d /tmp/tnt src/ru/polka/nas/Note.java test/ru/polka/nas/NoteTest.java && JAVA_TOOL_OPTIONS= java -cp {j}:/tmp/tnt ru.polka.nas.NoteTest"); print(x.stdout, "\n".join(l for l in x.stderr.splitlines() if "Picked" not in l))
x=r("javac -encoding UTF-8 -d /tmp/ta src/ru/polka/nas/Marks.java test/ru/polka/nas/MarksTest.java && JAVA_TOOL_OPTIONS= java -cp /tmp/ta ru.polka.nas.MarksTest"); print(x.stdout, "\n".join(l for l in x.stderr.splitlines() if "Picked" not in l))
S="src/ru/polka/nas/"; x=r(f"rm -rf /tmp/te; javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/te $(find test/fake -name '*.java') "+" ".join(S+k+".java" for k in "Edits Syno Rr Immich Near Quick Twin Mirror NasSide Pair Throttle Say".split())+f" test/ru/polka/nas/EditsTest.java && JAVA_TOOL_OPTIONS= java -cp /tmp/te:{j} ru.polka.nas.EditsTest"); print(x.stdout, "\n".join(l for l in x.stderr.splitlines() if "Picked" not in l and "Note" not in l))
x=r(f"rm -rf /tmp/tf; mkdir /tmp/tf; javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/tf "+" ".join(S+k+".java" for k in "Face Health Copies Tally Say".split())+f" test/ru/polka/nas/FaceTest.java && JAVA_TOOL_OPTIONS= java -cp /tmp/tf:{j} ru.polka.nas.FaceTest"); print(x.stdout, "\n".join(l for l in x.stderr.splitlines() if "Picked" not in l and "Note" not in l))
import sqlite3
x=r("javac -encoding UTF-8 -d /tmp/ta src/ru/polka/nas/Marks.java src/ru/polka/nas/Dirs.java test/ru/polka/nas/DirsTest.java && JAVA_TOOL_OPTIONS= java -cp /tmp/ta ru.polka.nas.DirsTest"); db=sqlite3.connect(":memory:"); db.execute("create table f(_id integer,media_type integer,date_added integer,relative_path text)")
for i,d in enumerate(["DCIM/Camera/","dcim/100/","Movies/It's/","Pictures/A/","Pictures/A/","Download/","Movies/It's/","DCIM/Camera/","Pictures/"],1): db.execute("insert into f values(?,1,5,?)",(i,d))
for l in x.stdout.splitlines():
    _,n,q,w=l.split("\t") if l.count("\t")==3 else l.split("\t")+[""]; g=",".join(str(a) for a, in db.execute(q)); print("PASS" if g==w else "FAIL","folders:",n,"" if g==w else (g,w,q))
print("\n".join(l for l in x.stderr.splitlines() if "Picked" not in l))
x=r(f"rm -rf /tmp/tn; mkdir /tmp/tn; javac -nowarn -encoding UTF-8 -cp {j}:lib/jsch.jar -d /tmp/tn "+" ".join(S+k+".java" for k in "News Arc Syno Rr Immich Near Quick Throttle Errors Ssh Own Curve Say".split())+" test/ru/polka/nas/NewsTest.java"+f" 2>/tmp/tn.err; JAVA_TOOL_OPTIONS= java -cp /tmp/tn:{j} ru.polka.nas.NewsTest"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if "Picked" not in l))
x=r(f"javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/tn src/ru/polka/nas/ToPage.java test/ru/polka/nas/ToPageTest.java; JAVA_TOOL_OPTIONS= java -cp /tmp/tn:{j} ru.polka.nas.ToPageTest"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if "Picked" not in l))
src=open("src/ru/polka/nas/MainActivity.java",encoding="utf-8").read(); print("PASS" if src.count("reply(id, true,")==1 and "reply(id, true, ToPage.json(" in src else "FAIL","answer: there is no other way to the page")
# the backup itself
import os,time
if os.path.exists("/tmp/phone.db"): os.remove("/tmp/phone.db")
db=sqlite3.connect("/tmp/phone.db"); db.execute("create table f(_id integer,_display_name text,_size integer,date_modified integer,media_type integer,date_added integer,relative_path text,datetaken integer)"); old=int(time.time())-5000
for i in range(1,13): db.execute("insert into f values(?,?,100,?,1,?,?,0)",(i,f"n{i}",old+i,old+i,"DCIM/Camera/" if i<7 else "Pictures/A/" if i<10 else "Pictures/B/"))
db.commit(); x=r(f"rm -rf /tmp/tb; mkdir /tmp/tb; javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/tb $(find test/fakephone -name '*.java') "+" ".join(S+k+".java" for k in "Backup Dirs Marks Say".split())+f" test/ru/polka/nas/BackupTest.java 2>/tmp/tb.err; JAVA_TOOL_OPTIONS= timeout 60 java -cp /tmp/tb:{j} ru.polka.nas.BackupTest /tmp/phone.db"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if "Picked" not in l))
# Immich 2, 3 and 4
import mock_immich as I
W=[I.serve(5930+i,n=60,major=i+2).w for i in range(3)]; W[1].keys["weakKEY0123456789abcdef"]=["asset.read","user.read"]; M.serve(5933)
class Ord(http.server.BaseHTTPRequestHandler):
    def log_message(s,*a): pass
    def do_GET(s):
        _,i,c=s.path.split("/"); c,_,v=c.partition("="); w=W[int(i)]; t=""
        if c in("limit","quota","spoil","down"): setattr(w,c,int(v))
        if c in("lost","edit"): w.a[-1][c]=bool(int(v))
        if c=="tokens": t=str(len(w.tokens))
        if c=="bad": t=str(len(w.bad))
        if c=="why": t=str(w.bad[:2]).replace("\n"," ")
        if c=="keyed": t=str(len([1 for x in w.log if not x[1].startswith("server/ping")]))
        b=t.encode(); s.send_response(200); s.send_header("Content-Length",str(len(b))); s.end_headers(); s.wfile.write(b)
threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1",5935),Ord).serve_forever,daemon=True).start()
x=r(f"javac -nowarn -encoding UTF-8 -cp {j}:/tmp/tc -d /tmp/tc test/ru/polka/nas/ImmichTest.java && JAVA_TOOL_OPTIONS= timeout 90 java --add-opens java.base/java.net=ALL-UNNAMED -Dstdout.encoding=UTF-8 -Dhttp.nonProxyHosts='127.0.0.1|localhost' -cp {j}:/tmp/tc ru.polka.nas.ImmichTest http://127.0.0.1:5930 http://127.0.0.1:5931 http://127.0.0.1:5932 http://127.0.0.1:5933 http://127.0.0.1:5935"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if "Picked" not in l))
