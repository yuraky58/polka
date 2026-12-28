"""Surveillance Station as its guide and the open clients describe it. Two ages: old (List says "enabled", recordings have startTime) and new (status, times only in file names)."""
import io,json,time
from PIL import Image,ImageDraw
A="SYNO.SurveillanceStation."; APIS=[A+x for x in("Camera","PTZ","Recording","Info")]
C=dict(on=True,age="new",stream=True,length=True,deny=False,count=True,log=[],key=0,n=0,shots=0,open=0,keys=[],host="10.13.13.9:5000",none=False,slow=0)
NAMES=["Ворота","Двор","Гараж"]; SEEN={1:0,2:0,3:0}
def pic(cam,n=0,w=640):
    h=w*9//16; im=Image.new("RGB",(w,h),["#8FB4D8","#B9D3EA","#4F545C"][cam-1]); d=ImageDraw.Draw(im); k=w/160
    P=lambda c,*a: d.polygon([(x*k,y*k) for x,y in a],fill=c)
    if cam==1: d.rectangle((0,52*k,w,h),fill="#8A8A86"); P("#5E5E5B",(62,90),(74,52),(88,52),(110,90)); P("#444",(14,34),(64,34),(64,60),(14,60)); P("#444",(98,34),(148,34),(148,60),(98,60))
    elif cam==2: d.rectangle((0,50*k,w,h),fill="#5F8F2B"); P("#EFC3AD",(84,28),(114,10),(146,28),(146,58),(84,58)); P("#93401F",(80,30),(114,8),(150,30)); d.ellipse((15*k,19*k,49*k,53*k),fill="#3B6D11")
    else: d.rectangle((0,62*k,w,h),fill="#33363B"); d.rectangle((24*k,14*k,136*k,62*k),fill="#7C828C"); P("#1F5FA0",(46,62),(56,46),(102,46),(114,62),(114,74),(46,74))
    x=(n*3)%150; d.rectangle((x*k,82*k,(x+8)*k,86*k),fill="#E8483A"); o=io.BytesIO(); im.save(o,"JPEG",quality=70); return o.getvalue()
def recs(cam):
    now=int(time.time()); l=[]
    for i in range(6):
        t=now-1200-i*5400; r=dict(id=cam*100+i,cameraId=cam,cameraName=NAMES[cam-1],sizeByte=(12+i)*1048576,videoCodec=3,locked=False)
        f=time.strftime("%Y%m%d",time.localtime(t))+"%s/%s-%s"%("PM",NAMES[cam-1],time.strftime("%Y%m%d-%H%M%S",time.localtime(t)))
        if C["age"]=="old": r.update(startTime=t,stopTime=t+95,reason=2 if i%2 else 1,filePath=f+".mp4")
        else: r["filePath"]=f+"-%d.mp4"%t
        if C["age"]=="mute": r.update(filePath="CAM%d/rec_%d.mp4"%(cam,cam*100+i),sizeByte=152 if i==0 else 920)
        r["_t"]=t
        l.append(r)
    return l
def handle(s,q,n,m):
    """s: ok(d), er(code), out(bytes,type,headers), h: the connection."""
    if not C["on"]: return s.er(102)
    if C["deny"]: return s.er(105)
    C["log"].append((n,m,{k:v for k,v in q.items() if k!="_sid"}))
    cam=int(q.get("cameraId",q.get("id","0")) or 0) if n!="Recording" else 0
    if n=="Camera":
        if m=="List":
            if C["none"]: return s.ok({"cameras":[],"total":0})
            return s.ok({"total":3,"cameras":[dict(id=i+1,**(dict(name=x,enabled=i!=2,status=0) if C["age"]=="old" else dict(newName=x,status=3 if i==2 else 1)),ip="192.168.1.9%d"%i,vendor="Hikvision",model="DS-2CD") for i,x in enumerate(NAMES)]})
        if m=="GetCapabilityByCamId": return s.ok(dict(ptzPan=2 if cam==1 else 0,ptzTilt=2 if cam==1 else 0,ptzZoom=2 if cam==1 else 0,ptzPresetNumber=9 if cam==1 else 0))
        if m=="GetSnapshot":
            C["shots"]+=1; time.sleep(C.get("snail",0))
            if cam==3: return s.er(400)
            return s.out(pic(cam,C["shots"],320 if q.get("profileType")=="2" else 640),"image/jpeg")
        if m=="GetLiveViewPath":
            C["key"]+=1; k="k%030d"%C["key"]; C["keys"].append(k); i=int(q["idList"]); U="http://%s/webapi/entry.cgi?api=SYNO.SurveillanceStation.VideoStreaming&version=1&method=Stream&format=mjpeg&cameraId=%d&StmKey=\"%s\""%(C["host"],i,k)
            return s.ok([dict(id=i,mjpegHttpPath=U if C["stream"] else "",rtspPath="rtsp://syno:key1@10.13.13.9:554/Sms=%d.unicast"%(i,))])
    if n=="VideoStreaming" and m=="Stream":
        assert q["StmKey"].strip('"') in C["keys"],q; h=s.h; C["asked"]=C.get("asked",0)+1; (time.sleep(5) if C.get("hang")==1 else None); h.send_response(200); h.send_header("Content-Type","multipart/x-mixed-replace;boundary=myboundary"); h.send_header("Connection","close"); h.end_headers(); C["open"]+=1; h.close_connection=True; (h.wfile.flush(),time.sleep(5)) if C.get("hang")==2 else None
        try:
            for i in range(C.get("frames",400)): b=pic(cam,i); h.wfile.write(b"--myboundary\r\nContent-Type: image/jpeg\r\n"+(b"Content-Length: %d\r\n"%len(b) if C["length"] else b"")+b"\r\n"+b+b"\r\n"); h.wfile.flush(); C["n"]+=1; time.sleep(.06)
        except OSError: pass
        finally: C["open"]-=1
        return
    if n=="PTZ":
        if C.get("deaf"): s.h.close_connection=True; s.h.connection.shutdown(2); return
        if m=="ListPreset": return s.ok({"total":2,"offset":0,"presets":[dict(id=4,name="Калитка"),dict(id=7,name="Стоянка")]})
        return s.ok()
    if n=="Recording":
        if m=="List":
            i=int(q["cameraIds"].strip('"')); a,z=int(q["fromTime"]),int(q["toTime"]); l=[r for r in recs(i) if a<=r["_t"]<z]; five=q["version"]=="5"
            if five and C["age"]=="mute" and C.get("nofive"): return s.er(104)
            for r in l:
                t=r.pop("_t")
                if five: r.update(eventId=r.pop("id"),startTime=t,stopTime=t+1800)
            return s.ok({"dsId":0,"total":len(l),("events" if five else "recordings"):l})
        if m=="CountByCategory":
            if not C["count"]: return s.er(103)
            assert q["reason"].strip('"')=="2,3,4,7",q; return s.ok({"total":SEEN[int(q["cameraIds"].strip('"'))]})
        if m=="GetThumbnail":
            e=json.loads(q["eventInfo"])[0]; assert set(e)=={"cameraId","archId","mountId","rec_group","targetTime"} and q["version"]=="5",q; C["thumbs"]=C.get("thumbs",0)+1
            return s.h.out(json.dumps({"success":True,"data":[{"thumbnail":__import__("base64").b64encode(pic(e["cameraId"],e["targetTime"]%50,320)).decode() if e["cameraId"]<3 else ""}]}).encode())
        if m=="Download": return s.out(b"MP4DATA"*3000,"video/mp4",{"Content-Disposition":"attachment"})
        if m=="Stream":
            b=bytes(i%251 for i in range(700000)); r=(s.h.headers.get("Range") or "bytes=0-")[6:].split("-"); a=int(r[0]); z=int(r[1]) if r[1] else len(b)-1; h=s.h
            h.send_response(206); h.send_header("Content-Type","video/mp4"); h.send_header("Accept-Ranges","bytes"); h.send_header("Content-Range","bytes %d-%d/%d"%(a,z,len(b))); h.send_header("Content-Length",str(z-a+1)); h.end_headers()
            try: h.wfile.write(b[a:z+1])
            except OSError: pass
            return
    return s.er(103)

# ---- RTSP: a camera with video and sound, everything in one connection
import socket,threading,hashlib,struct,re as _re
R=dict(alone=0,nofilm=False,live=False,strict=False,cut=0,chan=0,rr=0,codec="PCMU",auth="digest",audio=True,n=60,drop=False,log=[],raw=b"",aus=[])
def rtsp(port):
    v=socket.socket(); v.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); v.bind(("127.0.0.1",port)); v.listen(5)
    def one(k):
        film=snd=False; f=k.makefile("rb"); md=lambda x:hashlib.md5(x.encode()).hexdigest()
        try:
            while True:
                l=f.readline().decode("latin1")
                if not l: return
                while l.startswith("$"): raise OSError
                w,u,_=l.split(); h={}
                while True:
                    x=f.readline().decode().strip()
                    if not x: break
                    a,b=x.split(":",1); h[a.lower()]=b.strip()
                R["log"].append((w,u,h.get("transport",""),"@" in u)); c="CSeq: %s\r\n"%h["cseq"]; A=h.get("authorization",""); ok=True
                if R["auth"]=="digest": g=dict(_re.findall(r'(\w+)="([^"]*)"',A)); ok=A.startswith("Digest") and g["response"]==md(md("syno:RTSP:key1")+":abc:"+md(w+":"+u)) and g["uri"]==u
                if R["auth"]=="never": ok=False
                if not ok: k.sendall(("RTSP/1.0 401 Unauthorized\r\n"+c+'WWW-Authenticate: Basic realm="RTSP"\r\nWWW-Authenticate: Digest realm="RTSP", nonce="abc"\r\n\r\n').encode()); continue
                if w=="DESCRIBE":
                    d={"PCMU":"m=audio 0 RTP/AVP 0\r\na=control:trackID=2\r\n","PCMA":"m=audio 0 RTP/AVP 97\r\na=rtpmap:97 PCMA/16000\r\na=control:trackID=2\r\n","AAC":"m=audio 0 RTP/AVP 98\r\na=rtpmap:98 MPEG4-GENERIC/16000/1\r\na=fmtp:98 streamtype=5;profile-level-id=1;mode=AAC-hbr;sizelength=13;indexlength=3;indexdeltalength=3;config=1408\r\na=control:trackID=2\r\n","G726":"m=audio 0 RTP/AVP 99\r\na=rtpmap:99 G726-32/8000\r\na=control:trackID=2\r\n"}[R["codec"]]
                    b="v=0\r\no=- 0 0 IN IP4 10.13.13.9\r\ns=x\r\na=control:*\r\n"+R.get("vsdp","m=video 0 RTP/AVP 96\r\na=rtpmap:96 H265/90000\r\n")+"a=control:trackID=1\r\n"+(d if R["audio"] else "")
                    k.sendall(("RTSP/1.0 200 OK\r\n"+c+"Content-Base: rtsp://127.0.0.1:%d/Sms=1.unicast/\r\nContent-Type: application/sdp\r\nContent-Length: %d\r\n\r\n%s"%(port,len(b),b)).encode())
                elif w=="OPTIONS": k.sendall(("RTSP/1.0 200 OK\r\n"+c+"Public: OPTIONS, DESCRIBE, SETUP, PLAY, GET_PARAMETER\r\nServer: Mock/1.0\r\n\r\n").encode())
                elif w=="PLAY" and film and R["nofilm"]: k.sendall(("RTSP/1.0 454 Session Not Found\r\n"+c+"\r\n").encode())
                elif w=="SETUP": film=film or not u.endswith("2"); snd=snd or u.endswith("2"); ch=R["chan"] if u.endswith("2") else 2; k.sendall(("RTSP/1.0 200 OK\r\n"+c+"Transport: RTP/AVP/TCP;unicast;interleaved=%d-%d"%(ch,ch+1)+"\r\nSession: 77;timeout=6\r\n\r\n").encode())
                elif w=="PLAY" and film and not snd and R.get("film"):
                    k.sendall(b"RTSP/1.0 200 OK\r\n"+c.encode()+b"\r\n")
                    for p in R["film"]*20: k.sendall(b"$"+bytes([2])+struct.pack(">H",len(p))+p); time.sleep(.002)
                    return
                elif w=="PLAY":
                    assert h["session"]=="77"; P={"PCMU":0,"PCMA":97,"AAC":98}[R["codec"]]; pk=lambda ch,b:b"$"+bytes([ch])+struct.pack(">H",len(b))+b; o=b"RTSP/1.0 200 OK\r\n"+c.encode()+b"\r\n"
                    if R["live"]:
                        # sound as it comes, and a server that waits for receipts
                        k.sendall(o); st=[time.time(),time.time()]; i=0; ch=R["chan"]; R["rr"]=0
                        def ear():
                            try:
                                while True:
                                    a=f.read(1)
                                    if not a: return
                                    if a==b"$":
                                        g=f.read(3); z=f.read(struct.unpack(">H",g[1:])[0])
                                        assert g[0]==ch+1 and z[:2]==b"\x81\xc9" and len(z)%4==0 and z[32:34]==b"\x81\xca",z; st[1]=time.time(); R["rr"]+=1
                                    else:
                                        x=a+f.readline(); m=x.split()[0].decode(); n=""
                                        while True:
                                            y=f.readline().decode().strip()
                                            if not y: break
                                            if y.startswith("CSeq"): n=y
                                        R["log"].append((m,"","",False)); k.sendall(("RTSP/1.0 200 OK\r\n"+n+"\r\n\r\n").encode())
                            except (OSError,ValueError): pass
                        threading.Thread(target=ear,daemon=True).start()
                        while True:
                            now=time.time()
                            if R["strict"] and now-st[1]>2.6 or R["cut"] and now-st[0]>R["cut"]/1000 or R["alone"] and not film and now-st[0]>R["alone"]/1000: k.shutdown(socket.SHUT_RDWR); return
                            while i*.02<now-st[0]+.2: k.sendall(pk(ch,struct.pack(">BBHII",0x80,P,i&65535,i*160,9)+bytes([i%200+20])*160)); i+=1
                            time.sleep(.02)
                    if R["codec"]=="AAC":
                        for i in range(0,len(R["aus"]),2): g=R["aus"][i:i+2]; o+=pk(0,struct.pack(">BBHII",0x80,0x80|P,i,0,1)+struct.pack(">H",16*len(g))+b"".join(struct.pack(">H",len(x)<<3) for x in g)+b"".join(g))
                    else:
                        for i in range(0,len(R["raw"]),160): x=R["raw"][i:i+160]; ext=i==160; o+=pk(0,struct.pack(">BBHII",0x90 if ext else 0xA0 if i==320 else 0x80,P,i&65535,0,1)+(b"\0\0\0\1ABCD" if ext else b"")+x+(b"\0\0\3" if i==320 else b"")); o+=pk(1,b"rtcp")
                    k.sendall(o[:777]); time.sleep(.05); k.sendall(o[777:])
                    if R["drop"]: time.sleep(.1); return
                else: k.sendall(("RTSP/1.0 200 OK\r\n"+c+"\r\n").encode())
        except OSError: pass
        finally: f.close(); k.close()
    def loop():
        while True: threading.Thread(target=one,args=(v.accept()[0],),daemon=True).start()
    threading.Thread(target=loop,daemon=True).start()

# ---- the way of the web client: a WebSocket on the port of DSM
W=dict(code=0,shape="3",cut=0,seen={},beats=0,codec="AAC",split=True,refuse="")
def wire(s,q):
    """shape: how AAC arrives. 3: the tail of the wrapping in front; 4: the first four bytes at the end of the heading."""
    import base64
    W["opened"]=W.get("opened",0)+1; H=s.headers; W["seen"]=dict(q,cookie=H.get("Cookie") or "",tls=hasattr(s.connection,"cipher")); s.close_connection=True
    if W["refuse"]=="all" or W["refuse"]=="dsm" and "_sid" not in q or W["refuse"]=="own" and "_sid" in q: W["code8"]=True
    if W["code"] or H.get("Upgrade","").lower()!="websocket": s.send_response(W["code"] or 400); s.send_header("Content-Length","0"); return s.end_headers()
    s.send_response(101); s.send_header("Upgrade","websocket"); s.send_header("Connection","Upgrade"); s.send_header("Sec-WebSocket-Accept",base64.b64encode(hashlib.sha1((H["Sec-WebSocket-Key"]+"258EAFA5-E914-47DA-95CA-C5AB0DC85B11").encode()).digest()).decode()); s.end_headers(); s.wfile.flush(); k=s.connection
    def fr(b,op=2,fin=True): n=len(b); k.sendall(bytes([(128 if fin else 0)|op])+(bytes([n]) if n<126 else b"\x7e"+struct.pack(">H",n) if n<65536 else b"\x7f"+struct.pack(">Q",n))+b)
    def msg(h,b): fr(struct.pack(">I",len(h)+4)+h+b)
    if W.pop("code8",0): msg(b"close=1&reason=12",b""); return
    def ear():
        try:
            while True:
                a=s.rfile.read(2)
                if len(a)<2: return
                assert a[1]&128,"unmasked"; m=s.rfile.read(4); d=bytes(x^m[i&3] for i,x in enumerate(s.rfile.read(a[1]&127)))
                if a[0]==0x81 and d==b"keepAlive" or a[0]==0x8a and d==b"hi": W["beats"]+=1
        except (OSError,ValueError): pass
    threading.Thread(target=ear,daemon=True).start()
    try:
        if W.get("slow"): time.sleep(W["slow"]/1000)
        if q.get("profile")==W.get("dumb"):
            msg(b"vdoCodec=H265&adoCodec=",b"\0\0\0\1sps")
            for i in range(4000): msg(b"mediaType=1&msec=%d"%(i*50),b"\0\0\0\1\x26"+b"\0"*3000); time.sleep(.05)
            return
        if W["codec"]=="none": msg(b"vdoCodec=H265&adoCodec=",b"sps"); time.sleep(1); return
        aac=W["codec"]=="AAC"; x=b"1|16000|\x14\x08" if aac else b"1|8000|"; msg(b"vdoCodec=H265&adoCodec=%s&adoExtra=%d"%({"AAC":b"MPEG4-GENERIC"}.get(W["codec"],W["codec"].encode()),len(x)),b"\0\0\0\1sps"+x); fr(b"hi",9); t=time.time(); i=0; big=b"\x26"*70000; N4=b"\0\0\0\1"
        fr(struct.pack(">I",15)+b"mediaType=1"+N4+big[:40000],2,False); fr(big[40000:],0); msg(b"mediaType=1",N4+b"\x40\x01VPS1"); msg(b"mediaType=1",N4+b"\x42\x01SPS1"); msg(b"mediaType=1",N4+big[:500]); msg(b"mediaType=1",N4+b"\x02\x01"+b"\x05"*300) # a picture in two parts
        while time.time()-t<(W["cut"] if W["cut"]>0 else 60000)/1000:
            if aac:
                a=R["aus"][i%len(R["aus"])]; z=len(a)+7
                if W["shape"]=="3": msg(b"mediaType=2&msec=5",bytes([255,0xF1,0x60,0x40|z>>11,z>>3&255,(z&7)<<5|31,0xFC])+a)
                else: msg(b"mediaType=2&msec=5",a)
                if W["cut"]<0 and i+1==len(R["aus"]): break
                if W["cut"]>=0: time.sleep(.05)
            else: msg(b"mediaType=2",bytes([i%200+20])*160); msg(b"mediaType=1&msec=%d&key=1"%(i*20),big[:9000]); time.sleep(max(0,t+i*.02-time.time()))
            i+=1
        fr(b"\x03\xe8",8)
    except OSError: pass
