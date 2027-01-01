"""Cameras: the native side against a mock of Surveillance Station."""
import json,subprocess,sys,threading,http.server; sys.path.insert(0,'test'); import mock_dsm as M, mock_cam as K; from urllib.parse import parse_qsl
subprocess.run("openssl req -x509 -newkey rsa:2048 -nodes -keyout /tmp/wk.pem -out /tmp/wc.pem -days 9 -subj /CN=synology 2>/dev/null; cat /tmp/wk.pem /tmp/wc.pem > /tmp/wkc.pem",shell=True)
M.cams_on(); M.serve(5971); M.serve(5975,"/tmp/wkc.pem"); K.rtsp(5973)
# somebody on the way: hears every byte between the phone and the NAS
import socket as _s
TAP=[]
def tap(a,b):
    v=_s.socket(); v.setsockopt(_s.SOL_SOCKET,_s.SO_REUSEADDR,1); v.bind(("127.0.0.1",a)); v.listen(9)
    def pipe(x,y):
        try:
            while True:
                d=x.recv(65536)
                if not d: break
                TAP.append(d); y.sendall(d)
        except OSError: pass
        for k in(x,y):
            try: k.shutdown(2)
            except OSError: pass
    def loop():
        while True:
            x=v.accept()[0]; y=_s.create_connection(("127.0.0.1",b)); threading.Thread(target=pipe,args=(x,y),daemon=True).start(); threading.Thread(target=pipe,args=(y,x),daemon=True).start()
    threading.Thread(target=loop,daemon=True).start()
tap(5977,5975); tap(5978,5971)
S="-f lavfi -i sine=frequency=440:sample_rate=%d:duration=1 -ac 1"; ff=lambda a:subprocess.run("ffmpeg -v error "+a,shell=True,check=True,capture_output=True).stdout; RAW={}
for n,c,r in (("PCMU","pcm_mulaw",8000),("PCMA","pcm_alaw",16000)): f={"PCMU":"mulaw","PCMA":"alaw"}[n]; RAW[n]=ff(S%r+f" -c:a {c} -f {f} -"); open("/tmp/x."+f,"wb").write(RAW[n]); open(f"/tmp/want_{n}","wb").write(ff(f"-f {f} -ar {r} -ac 1 -i /tmp/x.{f} -f s16le -"))
d=ff(S%16000+" -c:a aac -f adts -"); A=[]
while d: z=(d[3]&3)<<11|d[4]<<3|d[5]>>5; A.append(d[7:z]); d=d[z:]
K.R["aus"]=A
# real video as ffmpeg sends it over RTP, big frames in pieces, small ones together
import socket,struct,re
FILM={}
for n,c in (("H264","libx264 -bf 0"),("H265","libx265 -x265-params log-level=none:bframes=0")):
    raw=f"/tmp/film_{n}."+n.lower(); ff(f"-y -f lavfi -i testsrc2=size=640x360:rate=10:duration=2 -pix_fmt yuv420p -c:v {c} -g 5 -b:v 3M {raw}"); u=socket.socket(socket.AF_INET,socket.SOCK_DGRAM); u.setsockopt(socket.SOL_SOCKET,socket.SO_RCVBUF,8<<20); u.bind(("127.0.0.1",5990)); u.settimeout(1.5); G=[]
    def rec():
        try:
            while True: G.append(u.recv(65536))
        except OSError: pass
    h=threading.Thread(target=rec); h.start(); ff(f"-re -r 10 -i {raw} -c copy -f rtp -sdp_file /tmp/film_{n}.sdp rtp://127.0.0.1:5990"); h.join(); u.close(); FILM[n]=G; open(f"/tmp/film_{n}.rtp","wb").write(b"".join(struct.pack(">I",len(x))+x for x in G))
sdp=open("/tmp/film_H265.sdp").read(); K.R["film"]=FILM["H265"]; K.R["vsdp"]=re.sub(r"m=video \d+","m=video 0",sdp[sdp.index("m=video"):]).replace("\r","").replace("\n","\r\n")
open("/tmp/want_AAC","wb").write(b"".join(A))
class Ctl(http.server.BaseHTTPRequestHandler):
    def log_message(s,*a): pass
    def do_GET(s):
        r=""
        for k,v in parse_qsl(s.path.split('?')[1]):
            if k=="log": r=",".join(" ".join(str(x) for x in (m,(q.get("direction") or q.get("control")).strip('"'),q["moveType"].strip('"'))) for n,m,q in K.C["log"] if n==v and "moveType" in q)
            elif k=="open": r=str(K.C["open"])
            elif k=="clear": K.C["log"].clear()
            elif k=="seen": K.SEEN[1]=int(v)
            elif k in("frames","hang"): K.C[k]=int(v)
            elif k=="asked": r=str(K.C.get("asked",0)); K.C["asked"]=0
            elif k=="codec": K.R[k]=v; K.R["raw"]=RAW.get(v,b"")
            elif k=="auth": K.R[k]=v
            elif k in("audio","drop","live","strict","nofilm"): K.R[k]=v=="1"
            elif k in("cut","chan","alone"): K.R[k]=int(v)
            elif k in("wcode","wcut","wslow"): K.W[k[1:]]=int(v)
            elif k in("wcodec","wshape","wrefuse","wdumb"): K.W[k[1:]]=v
            elif k=="wseen": r=json.dumps(K.W["seen"])
            elif k=="thumbs": r=str(K.C.get("thumbs",0))
            elif k=="serial": M.SERIAL[5975]=v
            elif k=="up": M.SERIAL[("up",5975)]=int(v)
            elif k=="nowho": M.SERIAL["deny"]=v=="1"
            elif k=="tap": d=b"".join(TAP); TAP.clear(); r="%d %s"%(len(d)," ".join(w for w in("mediaType","vdoCodec","_sid=","Cookie","passwd","StmKey","SurveillanceStation","ss_webstream") if w.encode() in d))
            elif k=="wopened": r=str(K.W.get("opened",0))
            elif k=="wbeats": r=str(K.W["beats"])
            elif k=="sizes": r=" ".join(q.get("profileType","") for n,m,q in K.C["log"] if m=="GetSnapshot")
            elif k=="snail": K.C["snail"]=float(v)
            elif k=="rr": r=str(K.R["rr"])
            elif k=="rtsp": r=" ".join("%s:%s"%(a,b) for a,b,_,_ in K.R["log"]); K.R["log"].clear()
            else: K.C[k]=v if k=="age" else v=="1"
        s.send_response(200); s.send_header("Content-Length",str(len(r))); s.end_headers(); s.wfile.write(r.encode())
threading.Thread(target=http.server.HTTPServer(('127.0.0.1',5972),Ctl).serve_forever,daemon=True).start()
j="/usr/share/java/json-android.jar"; x=subprocess.run(f"rm -rf /tmp/tk; mkdir /tmp/tk; javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/tk "+" ".join("src/ru/polka/nas/"+k+".java" for k in "Cams Rtsp Wire Seeker Syno Rr Immich Near Quick Throttle Errors Say".split())+f" test/ru/polka/nas/CamsTest.java && JAVA_TOOL_OPTIONS= timeout 200 java -Dstdout.encoding=UTF-8 -Dhttp.nonProxyHosts='127.0.0.1|localhost' -cp {j}:/tmp/tk ru.polka.nas.CamsTest http://127.0.0.1:5971 http://127.0.0.1:5972",shell=True,capture_output=True,text=True)
print("" if x.returncode==0 else "FAIL the run did not reach its end: %s"%x.returncode); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if "Picked" not in l and "Note" not in l))

import os
v="-f lavfi -i testsrc=size=160x90:rate=10:duration=12 -f lavfi -i anoisesrc=sample_rate=%d:duration=12:seed=7"
for n,r in (("ulaw",8000),("alaw",16000),("s16le",8000),("s16be",8000)): c={"ulaw":"pcm_mulaw","alaw":"pcm_alaw"}.get(n,"pcm_"+n); ff("-y "+v%r+f" -ac 1 -c:v mpeg4 -c:a {c} {'-movflags faststart' if n=='alaw' else ''} /tmp/rec_{n}.mov"); open(f"/tmp/rec_{n}.pcm","wb").write(ff(f"-i /tmp/rec_{n}.mov -vn -f s16le -"))
ff("-y "+v%8000+" -ac 1 -c:v rawvideo -c:a pcm_mulaw /tmp/rec_big.mov"); ff("-y "+v%16000+" -ac 1 -c:v mpeg4 -c:a aac /tmp/rec_aac.mp4"); ff("-y "+v%16000+" -map 0:v -c:v mpeg4 /tmp/rec_mute.mp4")
S="src/ru/polka/nas/"; x=subprocess.run(f"rm -rf /tmp/tv; mkdir /tmp/tv; sed 's/return at.isSiteLocalAddress()/return true/' {S}Cams.java > /tmp/tv/Cams.java; sed -i 's/m.group(2) == null ? \"554\" : m.group(2)/\"5973\"/' /tmp/tv/Cams.java; javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/tv $(find test/fakesound -name '*.java') /tmp/tv/Cams.java "+" ".join(S+k+".java" for k in "Heard Voice Feed Mp4a Rtsp Wire Seeker Syno Rr Immich Near Quick Throttle Errors Say".split())+f" test/ru/polka/nas/CamsTest.java test/ru/polka/nas/SoundTest.java && JAVA_TOOL_OPTIONS= timeout 230 java -Dstdout.encoding=UTF-8 -Dhttp.nonProxyHosts='127.0.0.1|localhost' -cp /tmp/tv:{j} ru.polka.nas.SoundTest http://127.0.0.1:5971 http://127.0.0.1:5972",shell=True,capture_output=True,text=True)
print("" if x.returncode==0 else "FAIL the run did not reach its end: %s"%x.returncode); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if "Picked" not in l and "Note" not in l))
md=lambda f:ff(f"-i {f} -f framemd5 -").split(b"\n",7)[-1]
for n in FILM: a=[l.split(b",")[-1] for l in ff(f"-i /tmp/film_{n}.{n.lower()} -f framemd5 -").splitlines() if not l.startswith(b"#")]; b=[l.split(b",")[-1] for l in ff(f"-i /tmp/got_{n}.{n.lower()} -f framemd5 -").splitlines() if not l.startswith(b"#")]; print("PASS" if a==b and len(a)==20 else "FAIL",f"{n}: every frame that went over RTP decodes to the same picture, {len(b)} of {len(a)}")
