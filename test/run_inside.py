"""The console of a container without SSH: Inside.java against a server that speaks as Container Manager does."""
import socket,threading,http.server,subprocess,json,hashlib,base64,os,pty,fcntl,termios,struct,select,sys,time,re
B={"code":0,"mute":False,"seen":set(),"pings":0,"ex":{},"socks":[]}; L=threading.Lock()
def msg(c,code,d):
    h=bytes([0x80|code])+(bytes([len(d)]) if len(d)<126 else bytes([126])+struct.pack(">H",len(d)) if len(d)<65536 else bytes([127])+struct.pack(">Q",len(d)))
    with c.lock: c.s.sendall(h+d)
say=lambda c,*a:msg(c,1,json.dumps(a).encode())
class C: pass
def words(cmd):
    import shlex
    q=None
    for i,ch in enumerate(cmd): # cut at the first "=" outside of quotes, as DSM does
        if q: q=None if ch==q else q
        elif ch in "'\"": q=ch
        elif ch=="=": cmd=cmd[:i]; break
    return shlex.split(cmd)
def tell(): 
    for c in list(B["socks"]):
        if c.role=="monitor":
            try: say(c,"list",[x for k,v in B["ex"].items() if v["n"]==c.name for x in (k,v["t"])]+[c.name,"main"])
            except OSError: pass
def kill(k):
    e=B["ex"].pop(k,None)
    if e and e.get("pid"):
        try: os.kill(e["pid"],9); os.waitpid(e["pid"],0)
        except OSError: pass
    tell()
def on(c,m):
    n=m[0]
    if n=="enter": c.name,c.role=m[1],m[2]; ok=c.name!="stopped"; say(c,"enter",ok); ok and c.role=="monitor" and tell()
    elif n=="create":
        if c.name=="nobash": return say(c,"create",False)
        w=words(m[1]); assert w[0]=="sh" and w[1]=="-c" and len(w)==3,w; k=hashlib.sha256(os.urandom(8)).hexdigest(); B["ex"][k]=dict(n=c.name,t="sh",w=w); say(c,"create",True); tell()
    elif n=="delete": kill(m[1])
    elif n=="attach":
        if m[2]: B["seen"].add("force")
        if c.name=="busy": return say(c,"attach",1504)
        e=B["ex"][m[1]]; pid,fd=pty.fork()
        if pid==0: os.environ["PS1"]="$ "; os.execvp(e["w"][0],e["w"])
        e["pid"]=pid; c.fd=fd; say(c,"attach",1503)
        def pump():
            import codecs; d=codecs.getincrementaldecoder("utf-8")("replace")
            while True:
                try: b=os.read(fd,1024)
                except OSError: b=b""
                if not b: break
                try: say(c,"data",d.decode(b))
                except OSError: return
            B["ex"].pop(m[1],None)
            try: say(c,"close",1501)
            except OSError: pass
            tell()
        threading.Thread(target=pump,daemon=True).start()
    elif n=="resize": fcntl.ioctl(c.fd,termios.TIOCSWINSZ,struct.pack("HHHH",m[1],m[2],0,0))
    elif n=="data": os.write(c.fd,m[1].encode())
class H(http.server.BaseHTTPRequestHandler):
    protocol_version="HTTP/1.1"
    def log_message(s,*a): pass
    def out(s,o,code=200):
        b=o if isinstance(o,bytes) else json.dumps(o).encode(); s.send_response(code); s.send_header("Content-Length",str(len(b))); s.end_headers(); s.wfile.write(b)
    def do_POST(s):
        q=s.rfile.read(int(s.headers.get("Content-Length",0))).decode(); s.api(q)
    def api(s,q):
        if "SYNO.API.Info" in q: return s.out(dict(success=True,data={"SYNO.API.Auth":dict(path="entry.cgi",minVersion=1,maxVersion=7),"SYNO.DSM.Network":dict(path="entry.cgi",minVersion=1,maxVersion=1)}))
        if "login" in q: return s.out(dict(success=True,data=dict(sid="SID123",synotoken="TOK",did="d")))
        if "DSM.Network" in q: return s.out(dict(success=True,data=dict(interfaces=[dict(id="eth0",ip=[dict(address="192.168.7.7")]),dict(id="lo",ip=[dict(address="127.0.0.1")])])))
        s.out(dict(success=True,data={}))
    def do_GET(s):
        if not s.path.startswith("/docker/ws"): return s.api(s.path)
        if B.get("inner") and s.headers["Origin"]!=B["inner"]: B["tries"]=B.get("tries",0)+1; return s.out(b"<h1>Bad Request</h1>",400)
        if B["code"]: return s.out(b"<html><head><title>x</title></head><body><h1>Bad  Request</h1>\r\nat nas.example.org:443<hr>nginx</body></html>",B["code"])
        h=s.headers; B["seen"].add("origin ok" if h["Origin"] in("http://"+h["Host"],"https://"+h["Host"]) else "origin %s"%h["Origin"]); B["seen"].add("cookie ok" if "id=SID123" in (h["Cookie"] or "") else "cookie bad")
        s.wfile.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: %s\r\n\r\n"%base64.b64encode(hashlib.sha1((h["Sec-WebSocket-Key"]+"258EAFA5-E914-47DA-95CA-C5AB0DC85B11").encode()).digest()).decode()).encode())
        c=C(); c.s=s.connection; c.lock=threading.Lock(); c.role=c.name=""; B["socks"].append(c); f=s.rfile; s.close_connection=True
        try:
            while True:
                a=f.read(2)
                if len(a)<2: break
                assert a[1]&0x80; n=a[1]&127
                if n==126: n=struct.unpack(">H",f.read(2))[0]
                elif n==127: n=struct.unpack(">Q",f.read(8))[0]
                k=f.read(4); d=bytes(x^k[i&3] for i,x in enumerate(f.read(n))); op=a[0]&15
                if op==9:
                    B["pings"]+=1
                    if not B["mute"]: msg(c,10,d)
                elif op==1: on(c,json.loads(d))
        except (OSError,ValueError): pass
        B["socks"].remove(c)
class Ctl(H):
    def do_GET(s):
        p=s.path; r=""
        if p=="/seen": r=", ".join(sorted(B["seen"]))+", pings %d"%B["pings"]
        elif p=="/open": r=str(len(B["ex"]))
        elif p=="/drop": [c.s.shutdown(2) for c in list(B["socks"])]
        elif p in("/mute","/loud"): B["mute"]=p=="/mute"
        elif p.startswith("/inner"): B["inner"]=p[6:]; B["tries"]=0
        elif p=="/tries": r=str(B.get("tries",0)); B["tries"]=0
        elif p in("/deaf","/hears"): B["deaf"]=p=="/deaf"
        elif p.startswith("/code"): B["code"]=int(p[5:])
        s.out(r.encode())
for port,h in ((5991,H),(5992,Ctl)):
    v=http.server.ThreadingHTTPServer(("127.0.0.1",port),h); v.daemon_threads=True; threading.Thread(target=v.serve_forever,daemon=True).start()
# two sites behind one port: without the name of the site the certificate of the wrong one is shown
import ssl; W="/tmp/insni"; os.makedirs(W,exist_ok=True); FP={}
for n in("nas.test","other.test"):
    subprocess.run(["openssl","req","-x509","-newkey","rsa:2048","-nodes","-days","2","-keyout",f"{W}/{n}.key","-out",f"{W}/{n}.crt","-subj","/CN="+n,"-addext","subjectAltName=DNS:"+n],check=True,capture_output=True); FP[n]=":".join("%02X"%b for b in hashlib.sha256(ssl.PEM_cert_to_DER_cert(open(f"{W}/{n}.crt").read())).digest())
CTX={}; NAMES=[]
for n in FP: CTX[n]=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); CTX[n].load_cert_chain(f"{W}/{n}.crt",f"{W}/{n}.key")
def sni(so,name,c): B["seen"].add("named" if name=="nas.test" else "unnamed"); so.context=CTX.get(name if not B.get("deaf") else "",CTX["other.test"])
CTX["other.test"].sni_callback=sni; CTX["other.test"].num_tickets=0; CTX["nas.test"].num_tickets=0 # a session that is taken up again shows no certificate at all
class T(http.server.ThreadingHTTPServer):
    daemon_threads=True
    def finish_request(s,r,a):
        try: r=CTX["other.test"].wrap_socket(r,server_side=True)
        except (OSError,ssl.SSLError): return
        s.RequestHandlerClass(r,a,s)
    def handle_error(s,*a): pass
threading.Thread(target=T(("127.0.0.1",5993),H).serve_forever,daemon=True).start(); open(W+"/hosts","w").write("127.0.0.1 nas.test\n127.0.0.1 localhost\n")
j="/usr/share/java/json-android.jar:lib/jsch.jar"; S="src/ru/polka/nas/"
x=subprocess.run(f"rm -rf /tmp/tin; mkdir /tmp/tin; javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/tin "+" ".join(S+k+".java" for k in "Inside Tty Ssh Own Curve Cams Seeker Wire Rtsp Syno Rr Immich Near Quick Throttle Errors Say".split())+f" test/ru/polka/nas/InsideTest.java && JAVA_TOOL_OPTIONS= timeout 90 java -Dstdout.encoding=UTF-8 -Djdk.net.hosts.file=/tmp/insni/hosts -Dhttp.nonProxyHosts='127.0.0.1|localhost|nas.test' -cp /tmp/tin:{j} ru.polka.nas.InsideTest http://127.0.0.1:5991 http://127.0.0.1:5992 https://nas.test:5993 {FP['nas.test']}",shell=True,capture_output=True,text=True)
print("" if x.returncode==0 else "FAIL the run did not reach its end: %s"%x.returncode); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if "Picked" not in l and "Note" not in l))
