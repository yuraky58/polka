# Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
"""A stand-in for Immich 2, 3 and 4, made after its published API: what one of these versions does not know is refused, as the real one does."""
import http.server,json,threading,hashlib,base64,uuid,datetime as D,re,urllib.parse as U,random,struct,zlib
KEY="polkaKEY0123456789abcdef"; ME=str(uuid.UUID(int=0xabc0000000004000800000000000abc0))
VER={2:(2,7,5),3:(3,4,1),4:(4,0,1)}
def png(rgb,w=8,h=8):
    ch=lambda t,d: struct.pack(">I",len(d))+t+d+struct.pack(">I",zlib.crc32(t+d))
    return b"\x89PNG\r\n\x1a\n"+ch(b"IHDR",struct.pack(">IIBBBBB",w,h,8,2,0,0,0))+ch(b"IDAT",zlib.compress(b"".join(b"\0"+bytes(rgb)*w for _ in range(h))))+ch(b"IEND",b"")
class World:
    def __init__(s,n=400,major=3,seed=5):
        r=random.Random(seed); s.major=major; s.a=[]; s.log=[]; s.bad=[]; s.keys={KEY:["all"]}; s.tokens=set(); s.limit=0; s.quota=False; s.smart=True; s.spoil=False; s.down=False; s.people=[]; s.albums=[]; s.lag=0; now=D.datetime.now(D.timezone.utc).replace(microsecond=0)
        for i in range(n):
            t=now-D.timedelta(days=i*2.7*r.random()+i,hours=r.random()*20); c=[r.randrange(40,220) for _ in range(3)]; vid=i%11==4
            s.add(("VID" if vid else "IMG")+t.strftime("_%Y%m%d_%H%M%S")+(".mp4" if vid else ".jpg"),png(c)+bytes(str(i),"ascii"),t,vid,r.choice([1.333,.75,1.778,1]),c,off=3,city=r.choice([("Казань","Россия",55.79,49.12),("Сочи","Россия",43.6,39.73),("Тбилиси","Грузия",41.71,44.79),None,None]))
        for i,n_ in enumerate(["Анна","Пётр","",""]): s.people.append(dict(id=str(uuid.UUID(int=0x1000000000004000800000000000 + i + (7<<100))),name=n_,birthDate=None,thumbnailPath="/x",isHidden=False,isFavorite=False,updatedAt="2026-01-01T00:00:00.000Z",of={x["id"] for x in s.a[i::7]}))
        if s.a: s.albums=[s.album("Отпуск",[x["id"] for x in s.a[5:40]]),s.album("Дача",[x["id"] for x in s.a[60:70]],shared=True)]
    def add(s,name,data,t,vid=False,ratio=1.333,rgb=(90,90,90),off=0,city=None):
        x=dict(id=str(uuid.uuid4()),name=name,data=data,t=t,off=off,vid=vid,ratio=ratio,rgb=rgb,fav=False,trash=False,city=city,sum=hashlib.sha1(data).digest(),desc="",hash=base64.b64encode(s.hash(rgb)).decode()); s.a.append(x); return x
    @staticmethod
    def hash(c):
        r,g,b=[v/255 for v in c]; l,p,q=(r+g+b)/3,(r+g)/2-b,r-g; n=round(63*l)|round(31.5+31.5*p)<<6|round(31.5+31.5*q)<<12; return bytes([n&255,n>>8&255,n>>16&255,7,8,9,10,11])
    def album(s,name,ids,shared=False): return dict(id=str(uuid.uuid4()),name=name,ids=list(ids),shared=shared,cover=ids[0] if ids else None,desc="")
    def local(s,x): return x["t"]+D.timedelta(hours=x["off"])
    def see(s,x,exif=True):
        l=s.local(x); iso=lambda d:d.strftime("%Y-%m-%dT%H:%M:%S.000Z"); o=dict(id=x["id"],type="VIDEO" if x["vid"] else "IMAGE",thumbhash=x["hash"],originalFileName=x["name"],originalMimeType="video/mp4" if x["vid"] else "image/jpeg",originalPath="/data/library/admin/2026/"+x["name"],fileCreatedAt=iso(x["t"]),fileModifiedAt=iso(x["t"]),localDateTime=iso(l),createdAt=iso(x["t"]),updatedAt=iso(x["t"]),isFavorite=x["fav"],isTrashed=x["trash"],isArchived=False,isOffline=False,checksum=base64.b64encode(x["sum"]).decode(),duration=(12000 if s.major>2 else "0:00:12.00000") if x["vid"] else (None if s.major>2 else "0:00:00.00000"),visibility="timeline",ownerId=ME,hasMetadata=True,people=[s.who(p) for p in s.people if x["id"] in p["of"]],tags=[],livePhotoVideoId=None)
        if exif: o["exifInfo"]=dict(make="Xiaomi",model="Xiaomi 15",fileSizeInByte=len(x["data"]),exifImageWidth=4096,exifImageHeight=2304,fNumber=1.6,focalLength=6.6,iso=320,exposureTime="1/69",lensModel="",city=x["city"] and x["city"][0],country=x["city"] and x["city"][1],state=None,latitude=x["city"] and x["city"][2],longitude=x["city"] and x["city"][3],description=x["desc"],dateTimeOriginal=iso(x["t"]),timeZone="UTC+3")
        return o
    def who(s,p): return {k:v for k,v in p.items() if k!="of"}
    def seeAl(s,a): 
        o=dict(id=a["id"],albumName=a["name"],description=a["desc"],assetCount=len([1 for x in s.a if x["id"] in a["ids"] and not x["trash"]]),albumThumbnailAssetId=a["cover"],shared=a["shared"],hasSharedLink=False,albumUsers=[dict(role="editor",user=dict(id="u",name="Ольга",email="o@x"))] if a["shared"] else [],order="desc",isActivityEnabled=True,createdAt="2026-01-01T00:00:00.000Z",updatedAt="2026-01-01T00:00:00.000Z",startDate="2025-01-01T00:00:00.000Z",endDate="2025-02-01T00:00:00.000Z"); 
        if s.major==2: o.update(assets=[],owner={},ownerId=ME)
        return o
    def pick(s,q):
        l=[x for x in s.a if x["trash"]==(q.get("isTrashed")=="true")]
        if "isFavorite" in q: l=[x for x in l if x["fav"]==(q["isFavorite"]=="true")]
        if "albumId" in q: a=next(a for a in s.albums if a["id"]==q["albumId"]); l=[x for x in l if x["id"] in a["ids"]]
        if "personId" in q: p=next(p for p in s.people if p["id"]==q["personId"]); l=[x for x in l if x["id"] in p["of"]]
        return sorted(l,key=lambda x:(s.local(x).date(),x["t"],x["name"]),reverse=q.get("order")!="asc")
TB="albumId isFavorite isTrashed key order personId slug tagId userId visibility withCoordinates withPartners withStacked timeBucket".split()
PERM=[("GET","timeline/","asset.read"),("GET","assets/statistics","asset.statistics"),("GET",r"assets/[^/]+/thumbnail","asset.view"),("GET",r"assets/[^/]+/video","asset.view"),("GET",r"assets/[^/]+/original","asset.download"),("GET","assets/","asset.read"),("POST","assets","asset.upload"),("PUT","assets","asset.update"),("PATCH","assets","asset.update"),("DELETE","assets","asset.delete"),("GET",r"people/[^/]+/statistics","person.statistics"),("GET","people","person.read"),("POST","people","person.merge"),("PUT","people","person.update"),("PATCH","people","person.update"),("PUT",r"albums/[^/]+/assets","albumAsset.create"),("DELETE",r"albums/[^/]+/assets","albumAsset.delete"),("GET","albums","album.read"),("POST","albums","album.create"),("PATCH","albums","album.update"),("GET","memories","memory.read"),("GET","map","map.read"),("POST","search","asset.read"),("GET","search","asset.read"),("POST","trash","asset.delete"),("GET","users/me","user.read")]
class H(http.server.BaseHTTPRequestHandler):
    protocol_version="HTTP/1.1"
    def log_message(s,*a): pass
    def out(s,b,t="application/json",r=200,h={}):
        if not isinstance(b,bytes): b=json.dumps(b,ensure_ascii=False).encode()
        s.send_response(r); s.send_header("Content-Type",t); s.send_header("Content-Length",str(len(b))); [s.send_header(k,v) for k,v in h.items()]; s.end_headers(); s.command!="HEAD" and s.wfile.write(b)
    def er(s,r,m): s.out(dict(message=m,error="x",statusCode=r,correlationId="q"),r=r)
    def data(s,b,t):
        m=re.match(r"bytes=(\d+)-(\d*)",s.headers.get("Range","")); h={"Accept-Ranges":"bytes","ETag":'W/"%d"'%len(b),"Cache-Control":"private, max-age=86400"}
        if not m: return s.out(b,t,h=h)
        a=int(m[1]); z=min(len(b)-1,int(m[2] or len(b)-1))
        if a>=len(b): return s.out(b"","text/plain",416)
        s.out(b[a:z+1],t,206,dict(h,**{"Content-Range":f"bytes {a}-{z}/{len(b)}"}))
    def go(s):
        w=s.server.w; p,_,qs=s.path.partition("?"); q=dict(U.parse_qsl(qs,keep_blank_values=True)); m=s.command; n=int(s.headers.get("Content-Length",0) or 0)
        if w.down: s.close_connection=True; return s.out(b"","text/plain",503)
        if w.limit and n>w.limit: s.close_connection=True; s.out(b"<html>413 Request Entity Too Large</html>","text/html",413); return
        body=s.rfile.read(n) if n else b""; js=None
        if s.headers.get("Content-Type","").startswith("application/json") and body: js=json.loads(body)
        if not p.startswith("/api/"): return s.out(b"<html>Immich</html>","text/html")
        p=p[5:]; key=s.headers.get("x-api-key"); tok=(s.headers.get("Authorization") or "").replace("Bearer ",""); w.log.append((m,p,q,js))
        def bad(why): w.bad.append((m,p,q,js,why)); s.er(400,"mock: "+why)
        def only(names):
            x=[k for k in q if k not in names]; return x and (bad("unknown "+",".join(x)) or True)
        if p=="server/ping": return s.out({"res":"pong"})
        if p=="server/version": return s.out(dict(zip(("major","minor","patch"),VER[w.major])))
        if p=="auth/login": 
            if js!={"email":"me@x.ru","password":"p&ss=ё"}: return s.er(401,"Incorrect email or password")
            t=uuid.uuid4().hex; w.tokens.add(t); return s.out(dict(accessToken=t,userId=ME,isAdmin=False,name="Юра",userEmail="me@x.ru"),r=201)
        if key is None and tok in w.tokens:
            if p=="api-keys" and m=="POST":
                import os; know=PERMS[w.major]; u=[x for x in js["permissions"] if x not in know]
                if u: return bad("unknown permission "+",".join(u))
                k="made"+uuid.uuid4().hex; w.keys[k]=js["permissions"]; return s.out(dict(apiKey={},secret=k),r=201)
            if p=="auth/logout": w.tokens.discard(tok); return s.out(dict(successful=True,redirectUri=""))
        if key not in w.keys: return s.er(401,"Invalid API key" if key else "Authentication required")
        may=w.keys[key]
        for mm,pp,x in PERM:
            if mm==m and re.match(pp,p):
                if "all" not in may and x not in may and not (x=="map.read" and w.major<3): return s.er(403,"Missing required permission: "+x)
                break
        if p=="api-keys/me": return s.out(dict(id="k",name="Polka",permissions=may))
        if p=="users/me": return s.out(dict(id=ME,name="Юра",email="me@x.ru"))
        if p=="server/features": return s.out(dict(smartSearch=w.smart,facialRecognition=True,map=True,trash=True,search=True))
        by={x["id"]:x for x in w.a}; edit=("PATCH",) if w.major>=4 else ("PUT",)
        if p=="timeline/buckets":
            if only(TB): return
            c={}; [c.__setitem__(k,c.get(k,0)+1) for x in w.pick(q) for k in [w.local(x).strftime("%Y-%m-01")]]; return s.out([dict(timeBucket=k,count=c[k]) for k in sorted(c,reverse=q.get("order")!="asc")])
        if p=="timeline/bucket":
            if only(TB): return
            import time; time.sleep(w.lag); l=[x for x in w.pick(q) if w.local(x).strftime("%Y-%m-01")==q["timeBucket"][:10]]; o=dict(id=[x["id"] for x in l],fileCreatedAt=[x["t"].strftime("%Y-%m-%dT%H:%M:%S") for x in l],localOffsetHours=[x["off"] for x in l],isImage=[not x["vid"] for x in l],isFavorite=[x["fav"] for x in l],isTrashed=[x["trash"] for x in l],thumbhash=[x["hash"] for x in l],ratio=[x["ratio"] for x in l],duration=[(12000 if w.major>2 else "00:00:12.000") if x["vid"] else None for x in l],visibility=["timeline"]*len(l),ownerId=[ME]*len(l),livePhotoVideoId=[None]*len(l),projectionType=[None]*len(l),city=[x["city"] and x["city"][0] for x in l],country=[x["city"] and x["city"][1] for x in l]); return s.out(o)
        if p=="assets/bulk-upload-check":
            k={x["sum"].hex():x for x in w.a}; return s.out(dict(results=[dict(id=a["id"],action="reject",reason="duplicate",assetId=k[a["checksum"]]["id"],isTrashed=k[a["checksum"]]["trash"]) if a["checksum"] in k else dict(id=a["id"],action="accept") for a in js["assets"]]))
        if p=="assets" and m=="POST":
            b=s.headers["Content-Type"].split("boundary=")[1].encode(); f={}; name=""; data=None
            for x in body.split(b"--"+b)[1:-1]:
                hd,_,v=x[2:].partition(b"\r\n\r\n"); v=v[:-2]; k=re.search(rb'name="([^"]+)"',hd)[1].decode()
                if k=="assetData": data=v; name=re.search(rb'filename="([^"]*)"',hd)[1].decode()
                else: f[k]=v.decode()
            if w.major==2 and not(f.get("deviceAssetId") and f.get("deviceId")): return bad("deviceAssetId must be a string")
            if not re.match(r"\d{4}-\d\d-\d\dT.*Z$",f.get("fileCreatedAt","")) or not f.get("fileModifiedAt"): return bad("fileCreatedAt")
            if w.quota: return s.er(400,"Quota has been exceeded!")
            if re.search(r"\.(txt|pdf)$",name): return s.er(400,"Unsupported file type "+name)
            had=next((x for x in w.a if x["sum"]==hashlib.sha1(data).digest()),None)
            if had: return s.out(dict(id=had["id"],status="duplicate"))
            x=w.add(f.get("filename") or name,data[:-1] if w.spoil else data,D.datetime.strptime(f["fileCreatedAt"],"%Y-%m-%dT%H:%M:%S.%fZ").replace(tzinfo=D.timezone.utc),vid=name.endswith(".mp4")); return s.out(dict(id=x["id"],status="created"),r=201)
        if p=="assets":
            if m not in edit+("DELETE",): return s.er(404,"Cannot %s /api/assets"%m)
            for i in js["ids"]:
                if m!="DELETE": by[i]["fav"]=js.get("isFavorite",by[i]["fav"])
                elif js.get("force"): w.a.remove(by[i])
                else: by[i]["trash"]=True
            return s.out(b"","text/plain",204)
        if p=="trash/restore/assets": [by[i].update(trash=False) for i in js["ids"]]; return s.out(dict(count=len(js["ids"])))
        if p=="assets/statistics": return s.out(dict(images=1,videos=1,total=2))
        g=re.match(r"assets/([^/]+)(?:/(.*))?$",p)
        if g:
            x=by.get(g[1])
            if not x: return s.er(400,"Not found or no asset.read access")
            if g[2] is None:
                if m=="GET": return s.out(w.see(x))
                if m not in edit: return s.er(404,"Cannot %s /api/assets"%m)
                x["fav"]=js.get("isFavorite",x["fav"]); return s.out(w.see(x))
            if "edited" in q and w.major<3: return bad("property edited should not exist")
            if g[2]=="thumbnail": 
                if q.get("size","thumbnail") not in("thumbnail","preview","fullsize"): return bad("size")
                return s.data(png(x["rgb"],*((250,190) if q.get("size")=="thumbnail" else (1440,1080))),"image/png")
            if g[2]=="original": return (s.er(500,"Internal server error") if w.major==2 else s.er(404,"Not Found")) if x.get("lost") else s.data(b"EDITED"+x["data"] if q.get("edited")=="true" and x.get("edit") else x["data"],"application/octet-stream")
            if g[2]=="video/playback": return s.data(b"PLAY"+x["data"]*40,"video/mp4") if x["vid"] else s.er(404,"Asset not found or asset is not a video")
        if p=="people":
            if m=="PUT":
                for c in js["people"]: next(a for a in w.people if a["id"]==c["id"]).update({k:v for k,v in c.items() if k!="id"})
                return s.out([dict(id=c["id"],success=True) for c in js["people"]])
            l=[a for a in w.people if q.get("withHidden")=="true" or not a["isHidden"]]; n=int(q.get("size",500)); i=(int(q.get("page",1))-1)*n; return s.out(dict(people=[w.who(a) for a in l[i:i+n]],total=len(w.people),hidden=0,hasNextPage=len(l)>i+n))
        g=re.match(r"people/([^/]+)(?:/(.*))?$",p)
        if g:
            a=next((a for a in w.people if a["id"]==g[1]),None)
            if not a: return s.er(400,"Person not found")
            if g[2]=="thumbnail": return s.data(png((200,170,150),250,250),"image/png")
            if g[2]=="statistics": return s.out(dict(assets=len(a["of"])))
            if g[2]=="merge":
                for i in js["ids"]: o=next(o for o in w.people if o["id"]==i); a["of"]|=o["of"]; w.people.remove(o)
                return s.out([dict(id=i,success=True) for i in js["ids"]])
            if m=="GET": return s.out(w.who(a))
            if m not in edit: return s.er(404,"Cannot %s /api/people"%m)
            if js.get("featureFaceAssetId") and js["featureFaceAssetId"] not in a["of"]: return s.er(400,"Invalid assetId for feature face")
            a.update({k:v for k,v in js.items() if k in a}); a["cover"]=js.get("featureFaceAssetId"); a["updatedAt"]="2026-02-02T00:00:00.000Z"; return s.out(w.who(a))
        if p=="albums":
            if m=="GET": return s.out([w.seeAl(a) for a in w.albums])
            a=w.album(js["albumName"],js.get("assetIds",[])); w.albums.append(a); return s.out(w.seeAl(a),r=201)
        g=re.match(r"albums/([^/]+)(/assets)?$",p)
        if g:
            a=next(a for a in w.albums if a["id"]==g[1])
            if g[2]:
                r=[]
                for i in js["ids"]:
                    has=i in a["ids"]; good=has==(m=="DELETE"); r.append(dict(id=i,success=good,**({} if good else {"error":"duplicate" if m=="PUT" else "not_found"}))); good and (a["ids"].append(i) if m=="PUT" else a["ids"].remove(i))
                return s.out(r)
            if m=="PATCH": a["name"]=js.get("albumName",a["name"]); a["cover"]=js.get("albumThumbnailAssetId",a["cover"])
            return s.out(w.seeAl(a))
        if p in("search/smart","search/metadata"):
            if p.endswith("smart") and not w.smart: return s.er(400,"Smart search is not enabled")
            l=[x for x in w.a if not x["trash"]]; l.sort(key=lambda x:x["t"],reverse=True)
            if js.get("type"): l=[x for x in l if x["vid"]==(js["type"]=="VIDEO")]
            if js.get("query"): l=l[:130]
            if js.get("originalFileName"): l=[x for x in l if js["originalFileName"].lower() in x["name"].lower()]
            if js.get("city"): l=[x for x in l if x["city"] and x["city"][0]==js["city"]]
            if not 1<=js.get("size",250)<=1000: return bad("size")
            n=js.get("size",250); i=(js.get("page",1)-1)*n; o=dict(assets=dict(items=[w.see(x,False) for x in l[i:i+n]],nextPage=str(js.get("page",1)+1) if len(l)>i+n else None,total=n,count=n,facets=[])); w.major<4 and o.update(albums={}); return s.out(o)
        if p=="search/cities": 
            c={}; [c.setdefault(x["city"][0],x) for x in w.a if x["city"] and not x["trash"]]; return s.out([w.see(x) for x in c.values()])
        if p=="map/markers": return s.out([dict(id=x["id"],lat=x["city"][2],lon=x["city"][3],city=x["city"][0],state=None,country=x["city"][1]) for x in sorted(w.a,key=lambda x:x["t"],reverse=True) if x["city"] and not x["trash"]])
        if p=="memories":
            if "for" in q and not re.match(r"\d{4}-\d\d-\d\d$",q["for"]): return bad("for")
            now=D.datetime.now(); o=[]
            for k in (1,3): l=w.a[k*9:k*9+5]; o.append(dict(id=str(uuid.uuid4()),type="on_this_day",data=dict(year=now.year-k),memoryAt="%d-%02d-%02dT00:00:00.000Z"%(now.year-k,now.month,now.day),isSaved=False,assets=[w.see(x) for x in l],createdAt="",updatedAt="",ownerId=ME))
            return s.out(o)
        bad("no such request")
    do_GET=do_POST=do_PUT=do_DELETE=do_PATCH=do_HEAD=go
_all="user.read asset.read asset.view asset.download asset.upload asset.update asset.delete asset.statistics timeline.read album.read album.create album.update albumAsset.create albumAsset.delete person.read person.update person.merge person.statistics memory.read".split()
PERMS={2:_all,3:_all+["map.read"],4:_all+["map.read"]} # of those that Polka asks for
def serve(port,**k):
    s=http.server.ThreadingHTTPServer(("127.0.0.1",port),H); s.daemon_threads=True; s.w=World(**k); threading.Thread(target=s.serve_forever,daemon=True).start(); return s
