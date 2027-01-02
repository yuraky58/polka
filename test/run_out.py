"""Threats.java and Outside.java: the list of known holes, and who answers at the home address."""
import socket,ssl,threading,subprocess
r=lambda c:subprocess.run(c,shell=True,capture_output=True,text=True); SEEN=[]
r("rm -f /tmp/ok.pem /tmp/oc.pem; openssl req -x509 -newkey rsa:2048 -nodes -keyout /tmp/ok.pem -out /tmp/oc.pem -days 3 -subj /CN=nas"); ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); ctx.load_cert_chain("/tmp/oc.pem","/tmp/ok.pem")
def serve(body,tls=False,mute=False):
    L=socket.socket(); L.bind(("127.0.0.1",0)); L.listen(9)
    def one(c):
        try:
            if tls: c=ctx.wrap_socket(c,server_side=True)
            d=c.recv(4096); SEEN.append(d)
            if mute: threading.Event().wait(20)
            c.sendall(b"HTTP/1.1 200 OK\r\nContent-Length: %d\r\n\r\n"%len(body)+body); c.close()
        except OSError: pass
    def loop():
        while True: threading.Thread(target=one,args=(L.accept()[0],),daemon=True).start()
    threading.Thread(target=loop,daemon=True).start(); return L.getsockname()[1]
P=[serve(b"<html><script src='webman/x.js'></script>",tls=True),serve(b"<title>Synology DiskStation</title>"),serve(b"<h1>It works</h1>"),serve(b"",mute=True)]; q=socket.socket(); q.bind(("127.0.0.1",0)); P.append(q.getsockname()[1]); S="src/ru/polka/nas/"; j="/usr/share/java/json-android.jar:lib/jsch.jar"
E=open("test/run_any.py").read(); k=E[E.index('for k in "')+10:]; k=k[:k.index('"')]
x=r(f"rm -rf /tmp/tou; mkdir /tmp/tou; javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/tou "+" ".join(S+n+".java" for n in dict.fromkeys((k+" Arc Threats Outside").split()))+f" test/ru/polka/nas/OutTest.java && JAVA_TOOL_OPTIONS= timeout 60 java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp {j}:/tmp/tou ru.polka.nas.OutTest {' '.join(map(str,P))}")
print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if "Picked" not in l)); print("" if "PASS outside to the end" in x.stdout else "FAIL broke off before its end")
b=b" ".join(SEEN).lower(); print("PASS nothing but a request for the first page is sent" if b and b"authorization" not in b and b"cookie" not in b and b"id=" not in b else "FAIL something else was sent")
