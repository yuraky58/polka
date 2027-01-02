"""The console of a container in Proxmox: PveTty.java against a server that does as pveproxy and termproxy do, with a real shell behind it."""
import socket,ssl,threading,subprocess,json,hashlib,base64,os,pty,fcntl,termios,struct,select,re,urllib.parse
r=lambda c:subprocess.run(c,shell=True,capture_output=True,text=True)
r("cd /tmp && rm -f ptk.pem ptc.pem; openssl req -x509 -newkey rsa:2048 -nodes -keyout /tmp/ptk.pem -out /tmp/ptc.pem -days 3 -subj /CN=pve")
def recv(c,n):
    b=b""
    while len(b)<n:
        d=c.recv(n-len(b))
        if not d: raise EOFError
        b+=d
    return b
def frame(c,d,code=2,lock=threading.Lock()):
    h=bytes([0x80|code])+(bytes([len(d)]) if len(d)<126 else bytes([126])+struct.pack(">H",len(d)) if len(d)<65536 else bytes([127])+struct.pack(">Q",len(d)))
    with lock: c.sendall(h+d)
def serve(c):
    try:
        c=ctx.wrap_socket(c,server_side=True)
        while True:
            h=b""
            while b"\r\n\r\n" not in h:
                d=c.recv(1)
                if not d: return
                h+=d
            h=h.decode(); m,p,_=h.split("\r\n")[0].split(" "); H={k.lower():v for k,v in (l.split(": ",1) for l in h.split("\r\n")[1:] if ": " in l)}; body=recv(c,int(H.get("content-length","0"))).decode()
            user="root@pam" if H.get("cookie")=="PVEAuthCookie=T1%2B%3D" else "root@pam!polka" if H.get("authorization")=="PVEAPIToken=root@pam!polka=secret-1" else ""
            def say(o,code="200 OK"): b=json.dumps(o).encode(); c.sendall(f"HTTP/1.1 {code}\r\nContent-Length: {len(b)}\r\n\r\n".encode()+b)
            if p=="/api2/json/access/ticket": say({"data":{"ticket":"T1+=","CSRFPreventionToken":"C1"}}); continue
            if not user: say({},"401 no"); continue
            g=re.fullmatch(r"/api2/json/nodes/pve/lxc/(\d+)/(termproxy|vncwebsocket)(?:\?(.*))?",p)
            if not g: say({"data":[]}); continue
            if g[2]=="termproxy":
                if m!="POST" or user=="root@pam" and H.get("csrfpreventiontoken")!="C1": say({},"401 csrf"); continue
                say({"data":{"port":5901,"ticket":"PVEVNC:6&A+/=::x","user":user,"upid":"UPID:x"}}); continue
            q=urllib.parse.parse_qs(g[3]); assert q=={"port":["5901"],"vncticket":["PVEVNC:6&A+/=::x"]},q
            c.sendall(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: upgrade\r\nSec-WebSocket-Accept: "+base64.b64encode(hashlib.sha1((H["sec-websocket-key"]+"258EAFA5-E914-47DA-95CA-C5AB0DC85B11").encode()).digest()).decode()+"\r\n\r\n").encode()); return shell(c,user,g[1])
    except (OSError,EOFError): pass
def shell(c,user,vm):
    buf=b""; pid=fd=None
    def take():
        a,b=recv(c,2); n=b&127; assert a&0x80 and b&0x80
        if n==126: n=struct.unpack(">H",recv(c,2))[0]
        elif n==127: n=struct.unpack(">Q",recv(c,8))[0]
        k=recv(c,4); d=recv(c,n); return a&15,bytes(x^k[i&3] for i,x in enumerate(d))
    code,d=take(); 
    if vm=="666" or d!=(user+":PVEVNC:6&A+/=::x\n").encode(): c.close(); return
    pid,fd=pty.fork()
    if pid==0: os.environ["LANG"]="C.UTF-8"; os.execvp("bash",["bash","--norc"])
    frame(c,b"OK")
    def out():
        while True:
            try: d=os.read(fd,1001)
            except OSError: break
            if not d: break
            frame(c,d)
        try: frame(c,b"\x03\xe8",8); c.shutdown(2)
        except OSError: pass
    threading.Thread(target=out,daemon=True).start()
    while True:
        code,d=take()
        if code==9: frame(c,d,10); continue
        if code==8: return
        buf+=d
        while buf:
            if buf[:1]==b"2": buf=buf[1:]; continue
            g=re.match(rb"1:(\d+):(\d+):",buf)
            if g: fcntl.ioctl(fd,termios.TIOCSWINSZ,struct.pack("HHHH",int(g[2]),int(g[1]),0,0)); buf=buf[g.end():]; continue
            g=re.match(rb"0:(\d+):",buf); assert g,buf[:40]; n=int(g[1])
            if len(buf)<g.end()+n: break
            os.write(fd,buf[g.end():g.end()+n]); buf=buf[g.end()+n:]
ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); ctx.load_cert_chain("/tmp/ptc.pem","/tmp/ptk.pem"); L=socket.socket(); L.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); L.bind(("127.0.0.1",0)); L.listen(20)
def loop():
    while True: threading.Thread(target=serve,args=(L.accept()[0],),daemon=True).start()
threading.Thread(target=loop,daemon=True).start(); S="src/ru/polka/nas/"; j="/usr/share/java/json-android.jar:lib/jsch.jar"
x=r(f"rm -rf /tmp/tpt; mkdir /tmp/tpt; javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/tpt "+" ".join(S+k+".java" for k in "Pve PveTty Inside Tty Wire Rtsp Cams Seeker Any AnyOps Other Ills Health Syno Rr Ssh Own Curve Immich Near Quick Throttle Errors Say Slices NasSide Pair Mirror Twin".split())+f" test/ru/polka/nas/PveTtyTest.java && JAVA_TOOL_OPTIONS= timeout 90 java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp {j}:/tmp/tpt ru.polka.nas.PveTtyTest {L.getsockname()[1]}")
print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if "Picked" not in l)); print("" if "PASS console to the end" in x.stdout else "FAIL broke off before its end")
