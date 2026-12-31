import time as _t
def until(pg,f,ms):
    # wait for the thing itself, not for a guess of how long it takes
    end=_t.time()+ms/1000
    while _t.time()<end:
        try:
            if f(): return True
        except Exception: pass
        pg.wait_for_timeout(50)
    return False
import sys,json,urllib.parse as U,urllib.request as R,time; sys.path.insert(0,'test'); import mock_dsm as M
from playwright.sync_api import sync_playwright
import os; PORT=int(os.environ.get('POLKA_PORT','5902')); M.serve(PORT); st={"sid":None,"tr":[],"cert":False,"calls":[]}
O=R.build_opener(R.ProxyHandler({}))
def http(q): return O.open(f"http://127.0.0.1:{PORT}/webapi/entry.cgi",U.urlencode(q).encode()).read()
PH=[{"id":1,"name":"IMG_2041.jpg","rel":"","size":4200000,"mtime":0,"mime":"image/jpeg"},{"id":2,"name":"Акт осмотра окон.pdf","rel":"","size":1240000,"mtime":0},{"id":3,"name":"Смета на ремонт.xlsx","rel":"","size":190000,"mtime":0},{"id":4,"name":"Гарантия Seagate.pdf","rel":"","size":320000,"mtime":0},{"id":5,"name":"Замеры.docx","rel":"","size":45000,"mtime":0},{"id":6,"name":"Замеры.docx","rel":"","size":46000,"mtime":0},{"id":7,"name":"Двор.mp4","rel":"","size":214000000,"mtime":0},{"id":8,"name":"чек.jpg","rel":"","size":-1,"mtime":0}]
for i,f in enumerate(PH): f["mtime"]=int((time.time()-86400*[.1,.3,1,3,9,9.1,33,60][i])*1000)
WT=dict(on=False,gone=False,last=0,allowed=True); SSHK=[False]; OF=dict(list=[],running=False,name='',got=0); AP=dict(lock=False,docs=False,lang={'is':'','have':['en']}); NW=dict(mine='8.12',asked=True,on=False,at=0,last=None)
FR=dict(running=False,stage='',done=0,total=0,n=0,bytes=0,missing=0,name='',error='',can=True); CO=dict(on=False,nas='',dir='/home/Polka/Контакты',last=0,count=0,error='',allowed=True)
BK=dict(team=False,always=False,exempt=False,on=False,nas="",wifi=True,charge=False,src="camera",dirs=[],last=0,sent=0,had=0,failed=0,error="",allowed=True,running=False,done=0,total=0,name="")
NAS=[]; CUR=[""]; OFF=[False]; PINGS=[]; HM=["refused"]
def state(): return {"list":[dict(n) for n in NAS],"current":CUR[0]}
def push(pg):
    u=st.get("mus"); v=None if not u else dict(title=u["l"][u["i"]]["name"].rsplit(".",1)[0],artist="",path=u["l"][u["i"]]["path"],n=len(u["l"]),i=u["i"],pos=u.get("pos",0),dur=215000,time=int(time.time()*1000),on=u.get("on",True),ready=True,shuffle=u.get("mix",False),repeat=u.get("rep",False),art=0); st["mev"]=v
def handle(page,m,a):
    st["calls"].append((m,a))
    if m=="limit": return {"kb":0,"away":True}
    if m=="ping": PINGS.append(time.time()); return not OFF[0]
    if m=="boot": return dict(state(),limit={"kb":0,"away":True},players=st.get("players",[]),dark=False,transfers={"list":[],"active":0,"total":0},incoming=[],tab="",insets=[36,20],backup=BK,watch=WT,offline=OF,app=AP,news=NW,free=FR,contacts=CO,hinge=False)
    if m=="login":
        if not a["pin"] and a["url"].startswith("https"): raise Exception("cert:"+":".join(["9F","3A","C1","07"]*8))
        d=json.loads(http(dict(api="SYNO.API.Auth",method="login",account=a["user"],passwd=a["pass"],otp_code=a["otp"])))
        if not d["success"]: raise Exception("auth:%d"%d["error"]["code"])
        st["sid"]=d["data"]["sid"]; i=a["url"]
        if not any(n["id"]==i for n in NAS): NAS.append(dict(id=i,url=i,user=a["user"],name="",model="",signed=True))
        for n in NAS: n["signed"]=n["signed"] or n["id"]==i
        CUR[0]=i; return state()
    if m=="switch": CUR[0]=a["id"]; return state()
    if m=="name":
        for n in NAS:
            if n["id"]==a["id"]: n.update({k:v for k,v in a.items() if k!="id"})
        return state()
    if m=="logout":
        for n in NAS:
            if n["id"]==a["id"]: n["signed"]=False
        return state()
    if m=="said": return st.get("said",[])
    if m=="saidClear": st["said"]=[]; return None
    if m=="story": return "сеансов 1, повторных входов 0"
    if m=="news": NW.update(asked=True,on=a["on"],push=bool(a.get("push"))); return NW
    if m=="frames": return {"made":0,"failed":0,"why":""}
    if m=="voice": return ""
    if m=="newsLook":
        st["looks"]=st.get("looks",0)+1
        if st.get("nonews"): raise Exception("github")
        NW.update(at=1798300000000,last=st.get("newest")); return NW
    if m=="newsSeen": st["seen"]=a["ver"]; return None
    if m in("lock","docs"): AP[m]=a["on"]; return AP
    if m=="lang": AP['lang']['is']=a['is']; return None
    if m=="docsOpen": return None
    if m=="fullStop": return None
    if m=="has": return {"yes":True,"max":IVER[0]}
    if m=="frame":
        FRM_.append(a)
        if FRM_[0]=="bad": raise Exception("pic")
        FRM_[0].add(a["id"]); return None
    if m=="full":
        FL.append(a); w,h=FULLSIZE[0]
        if FULLSIZE[1]: raise Exception(FULLSIZE[1])
        z=1 if max(w,h)<=4500 else 2 if max(w,h)//4<2251 else 4; return dict(n="%040x"%(w*100000+len(FL)),w=w,h=h,bw=w//z,parts=z>1)
    if m=="docsTest": return 1
    if m=="offAdd": OF["list"].append(dict(id="z",nas=CUR[0],path=a["path"],last=int(time.time()*1000),files=12,bytes=48e6,failed=0,error="")); return OF
    if m=="offRemove": OF["list"][:]=[o for o in OF["list"] if o["path"]!=a["path"]]; return OF
    if m=="offList":
        if not a["path"]: return {"files":[{"path":o["path"],"name":o["path"].split("/")[-1],"isdir":True} for o in OF["list"]]}
        return {"files":[{"path":a["path"]+"/Договор.pdf","name":"Договор.pdf","isdir":False,"additional":{"size":123456,"time":{"mtime":1.7e9}}}]} if any(a["path"].startswith(o["path"]) for o in OF["list"]) else None
    if m=="scanSave": return [{"id":77,"name":a["name"],"rel":"","size":240000,"mtime":int(time.time()*1000),"mime":"application/pdf"}]
    if m=="watch": WT.update(a); return WT
    if m=="cams": return dict(list=[],mute=[],blind=False)
    if m=="watchNow": return {"found":1}
    if m=="ssh":
        if not a["trust"] and not SSHK[0]: return {"need":"key","fp":"SHA256:mJ0QW8d2pXlYb7wV1tR3uK5zN9sA4cE6fG8hI0jL2oM"}
        SSHK[0]=True; return {}
    if m=="reroute": return st.get("way")
    if m=="main":
        if st.get("main"): raise Exception(st["main"].pop(0)) if st["main"] else None
        for n in NAS:
            if n["id"]==CUR[0]:
                old=n["url"]; n["url"]=a["url"]
                if "quickconnect" in old: n["qc"]=old.split("//")[1].split(".")[0]
        return state()
    if m=="home":
        if st.get("redir"): raise Exception(HM[0])
        if a["url"] and "5001" in a["url"] and HM[0]!="tls": raise Exception(HM[0])
        for n in NAS:
            if n["id"]==CUR[0]: n["home"]=a["url"] or ""
        return state()
    if m=="textGet":
        b=M.DATA.get(a["path"],b""); 
        if a["path"] not in M.FS: raise Exception("dsm:408")
        return dict(text=b.decode(),enc="UTF-8",bom=False,crlf=False,mtime=M.FS[a["path"]]["mtime"])
    if m=="textPut":
        o=M.FS.get(a["path"]); 
        if a["mtime"]>=0 and (o["mtime"] if o else 0)!=a["mtime"]: raise Exception("clash")
        b=a["text"].encode(); M.DATA[a["path"]]=b; M.FS[a["path"]]=dict(isdir=False,size=len(b),mtime=(o["mtime"] if o else int(time.time()))+1); return dict(mtime=M.FS[a["path"]]["mtime"])
    if m=="players": return st.get("players",[])
    if m=="pin": st["pin"]=a; return True
    if m=="pins": st["pins"]=a["items"]; return None
    if m=="music": st["mus"]=dict(l=a["items"],i=a["at"]); push(page); return None
    if m=="musicList": return [x["name"].rsplit(".",1)[0] for x in st["mus"]["l"]]
    if m=="musicDo":
        c=a["cmd"]; u=st["mus"]
        if c=="stop": st["mus"]=None
        elif c=="toggle": u["on"]=not u.get("on",True)
        elif c in("next","prev","at"): u["i"]=a["v"] if c=="at" else u["i"]+(1 if c=="next" else -1); u["pos"]=0
        elif c=="seek": u["pos"]=a["v"]
        elif c=="repeat": u["rep"]=bool(a["v"])
        elif c=="shuffle":
            now=u["l"][u["i"]]
            if a["v"]: u["plain"]=list(u["l"]); u["l"]=[now]+[x for x in reversed(u["l"]) if x is not now]
            else: u["l"]=u["plain"]
            u["i"]=u["l"].index(now); u["mix"]=bool(a["v"])
        push(page); return None
    if m=="quick":
        if st.get("quick"): raise Exception(st["quick"])
        for n in NAS:
            if n["id"]==CUR[0]: n["qc"]=a["id"] or ""
        return dict(state(),relay=True)
    if m=="thumbTest": return {"bytes":18000}
    if m=="alive": return st.get("alive",True)
    if m=="look": return st.get("dsm") or ("ok" if st.get("alive",True) else "timeout")
    if m=="where": w=st.get("where") or {"5001":"self","443":"timeout"}; g=[p for k in("ok","self") for p in("5001","443") if w[p]==k]; return dict(seen=w,**(dict(url="https://%s:%s"%(a["host"],g[0]),st=w[g[0]]) if g else {}))
    if m=="scan": return ["https://192.168.1.10:5001","http://192.168.1.31:5000"]
    if m=="backupGet": return BK
    if m=="battery": BK["exempt"]=True; return None
    if m=="backup": BK.update({k:a[k] for k in("on","wifi","charge","src","dirs","always","team","dest","lay") if k in a},nas=CUR[0]); st["fill"]=a.get("fill"); st["late"]=a.get("late"); return BK
    if m=="backupDirs": return [dict(path="DCIM/Camera/",n=2410,bytes=18e9,id=1,video=False),dict(path="Pictures/Screenshots/",n=312,bytes=4e8,id=2,video=False),dict(path="Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/",n=1204,bytes=6e8,id=3,video=False),dict(path="Movies/Полёт '26/",n=9,bytes=3e9,id=4,video=True)]
    if m=="set":
        if st.get("noset"): raise Exception("timeout")
        st["set"]=a; j=a["api"] in M.JSONF
        p={k:(json.dumps(v,ensure_ascii=False) if not isinstance(v,str) or j else v) for k,v in a["data"].items()}
        d=json.loads(http(dict(p,api=a["api"],method=a["method"],version=str(a["version"]),_sid=st["sid"])))
        if not d["success"]: raise Exception("dsm:%d"%d["error"]["code"])
        return d["data"]
    if m=="certImport": return None
    if m=="free": FR.update(running=True,stage="check",done=212,total=840,n=190,bytes=2400000000,name="IMG_1044.jpg"); return FR
    if m=="contacts": CO.update(on=a["on"],dir=a["dir"],nas=CUR[0]); return CO
    if m=="contactsNow": CO.update(last=int(time.time()*1000),count=318,nas=CUR[0]); return CO
    if m=="noteAttach":
        d=a["data"]; q=dict({k:json.dumps(v) for k,v in d.items()},api="SYNO.NoteStation.Note",method="set",_sid=st["sid"],attachment=json.dumps([dict(action="create",name="file0",source="IMG.jpg",ref=a["ref"])])); d=json.loads(http(q)); assert d["success"]; return d["data"]
    if m in("past","phoneNew"): return []
    if m=="arcLook": return dict(loader={"arc":"5.0.16","arx":"2.0.17"}.get(a.get("kind"),""),kind=a.get("kind"),control="5.1.41-0",builds=["7.2.2-72806-0"],platform="epyc7002",at=1)
    if m=="arcMark": return None
    if m=="look": return None
    if m=="api":
        if OFF[0]: raise Exception("timeout")
        d=json.loads(http(dict(api=a["api"],method=a["method"],**{"version":str(a.get("version",1)),**a["params"]},_sid=st["sid"])))
        if not d["success"]: raise Exception("dsm:%d"%d["error"]["code"])
        return d["data"]
    return None
IVER=[2]; FRM_=[]; FL=[]; PT=[]; FULLSIZE=[(4080,3072),""]; FP={}
def fullpic(w,h):
    if (w,h) not in FP:
        from PIL import Image,ImageDraw; im=Image.new("RGB",(w,h),"#d8d2c4"); d=ImageDraw.Draw(im)
        for i in range(0,w,24): d.line((i,0,i,h),fill="#222" if i%240 else "#c02020",width=2 if i%240 else 8)
        for i in range(0,h,24): d.line((0,i,w,i),fill="#2a4a8a" if i%240 else "#208040",width=2 if i%240 else 8)
        FP[(w,h)]=im
    return FP[(w,h)]
def main():
  with sync_playwright() as p:
    b=p.chromium.launch(); c=b.new_context(viewport={"width":412,"height":892},device_scale_factor=2,has_touch=True,locale="ru-RU"); pg=c.new_page(); pg.set_default_timeout(6000); errs=[]
    pg.on("pageerror",lambda e:(errs.append(str(e)+str(getattr(e,"stack",""))[:300]),print("PAGE",str(e),str(getattr(e,"stack",""))[:300]))); pg.on("console",lambda m:errs.append(m.text) if m.type=="error" and "404" not in m.text else None)
    def route(r):
        u=U.urlsplit(r.request.url); q=dict(U.parse_qsl(u.query))
        if u.path in("/full","/part"):
            import io; from PIL import Image; w,h=FULLSIZE[0]; im=fullpic(w,h); PT.append(q)
            if u.path=="/part": x,y,k,l,o=[int(q[z]) for z in "xywho"]; assert x>=0 and y>=0 and x+k<=w and y+l<=h,q; im=im.crop((x,y,x+k,y+l)); im=im.resize((o,max(1,l*o//k)))
            elif w>4500: im=im.resize((w//4,h//4))
            b=io.BytesIO(); im.save(b,"JPEG",quality=90); return r.fulfill(body=b.getvalue(),content_type="image/jpeg")
        if u.path=="/thumb":
            return r.fulfill(body=http(dict(api="SYNO.FileStation.Thumb",method="get",path=json.dumps(q["p"]),_sid=st["sid"])),content_type="image/jpeg")
        if u.path in("/scan","/flat"):
            from PIL import Image,ImageDraw; import io
            fl=u.path=="/flat"; im=Image.new("RGB",(600,800),"#fbfbf8" if fl else "#4a3b30"); d=ImageDraw.Draw(im); 
            if not fl: d.polygon([(90,90),(500,120),(540,720),(60,690)],fill="#e6e2d6")
            for y in range(12): d.rectangle((60 if fl else 130,60+y*(58 if fl else 44)+(0 if fl else 100),(540 if fl else 450)-(y%4)*40,70+y*(58 if fl else 44)+(0 if fl else 100)),fill="#222" if fl else "#6a6660")
            o=io.BytesIO(); im.save(o,"JPEG"); return r.fulfill(body=o.getvalue(),content_type="image/jpeg")
        if u.path=="/photo" and FRM_ and q.get("v") and (FRM_[0]=="bad" or q["p"] not in FRM_[0]): return r.fulfill(status=404)
        if u.path=="/photo":
            st["ph"]=st.get("ph",0)+1; return r.fulfill(body=http(dict(api="SYNO."+("FotoTeam" if q["x"]=="team" else "Foto")+".Thumbnail",method="get",id=q["p"],cache_key=json.dumps(q["t"]),type='"unit"',size=json.dumps(q["s"]),_sid=st["sid"]) if q["s"]!="face" else dict(api="SYNO."+("FotoTeam" if q["x"]=="team" else "Foto")+".Thumbnail",method="get",id=q["p"],cache_key=json.dumps(q["t"]),type='"person"',_sid=st["sid"])),content_type="image/jpeg")
        if u.path=="/note": return r.fulfill(body=http(dict(api="SYNO.NoteStation.Note",method="download",object_id=json.dumps(q["id"]),file_id=json.dumps(q["file"]),format='"raw"',_sid=st["sid"])),content_type="image/jpeg")
        if u.path=="/tile":
            from PIL import Image,ImageDraw; import io
            st["tiles"]=st.get("tiles",0)+1; im=Image.new("RGB",(256,256),"#e8e4da"); ImageDraw.Draw(im).rectangle((0,0,255,255),outline="#b8b0a0"); o=io.BytesIO(); im.save(o,"PNG"); return r.fulfill(body=o.getvalue(),content_type="image/png")
        if u.path=="/cover": return r.fulfill(status=404)
        if u.path in("/pdf","/phone"):
            st[u.path[1:]]=st.get(u.path[1:],0)+1; return r.fulfill(body=http(dict(api="SYNO.FileStation.Thumb",method="get",path=json.dumps("/x"+q.get("p",q.get("id",""))),size="small",_sid=st["sid"])),content_type="image/jpeg")
        if u.path=="/local" or u.path=="/favicon.ico": return r.fulfill(status=404)
        r.fulfill(path="assets"+u.path)
    c.route("https://polka.local/**",route)
    def nat(s,m,a):
        try:
            r={"ok":True,"v":handle(pg,m,json.loads(a))}
            if m in("music","musicDo"): r["mus"]=st["mev"]
            return r
        except Exception as e: return {"ok":False,"v":str(e)}
    pg.expose_binding("pyN",nat); pg.add_init_script("window.polkaNative={call:(i,m,a)=>pyN(m,a).then(r=>{__polka.res(i,r.ok,r.v);if('mus' in r)__polka.ev('music',r.mus)})}")
    ev=lambda n,v:pg.evaluate("([n,v])=>__polka.ev(n,v)",[n,v]); shot=lambda n:(pg.wait_for_timeout(350),pg.screenshot(path=f"/tmp/s/{n}.png"))
    T=lambda s,**k:pg.get_by_text(s,**k).locator("visible=true").first; B=lambda s,**k:pg.get_by_role("button",name=s,**k).first; names=lambda:pg.eval_on_selector_all(".row .nm,.cell .nm,.box .nm","e=>e.map(x=>x.textContent)")
    def ck(x,n): print("PASS" if x else "FAIL",n)
    D=lambda s:pg.locator(".dock nav button",has_text=s); back=lambda:(pg.evaluate("__polka.back()"),pg.wait_for_timeout(300)); W=pg.wait_for_timeout
    pg.goto("https://polka.local/index.html"); shot("01login"); B("192.168.1.10").click(); ck(pg.get_by_label("Адрес NAS").input_value()=="https://192.168.1.10:5001","NAS found in the network")
    W(250); pg.get_by_label("Адрес NAS").fill("192.168.1.10"); pg.get_by_label("Логин DSM").fill("otp"); pg.get_by_label("Пароль").fill("p&ss=ё"); B("Войти").click(); T("Это точно").wait_for()
    B("Доверять").click(); pg.get_by_label("Код двухфакторной проверки").fill("123456"); W(200); B("Войти").click(); T("Диск",exact=True) if 0 else pg.locator(".tube").first.wait_for(); T("Что ещё можно настроить").wait_for(); back(); W(250); ck(any(c[0]=="login" and c[1]["url"]=="https://192.168.1.10:5001" for c in st["calls"]),"address completed, 2FA")
    for _ in range(9): pg.evaluate("nasTick()"); W(60)
    shot("02nas"); ck(pg.locator(".tube").count()==13,"12 bays and an M.2 stick"); ck(NAS[0].get("macs")==["00-11-32-AA-BB-CC"],"MAC remembered"); ck(T("Drive 10: Предупреждение").is_visible(),"SMART warning on top")
    pg.locator(".dkc").click(); pg.locator(".dr",has=pg.locator(".no",has_text="10")).click(); T("TEST0010").wait_for(); shot("03disk"); back(); back()
    B("Пакеты").click(); T("Hyper Backup").wait_for(); shot("04pkgs"); pg.get_by_label("Synology Photos").click(); pg.locator(".sh .btn.del").click(); W(300); ck(M.PK["SynologyPhotos"][2]=="stop","package stopped after a question"); pg.get_by_label("Synology Photos").click(); W(300); ck(M.PK["SynologyPhotos"][2]=="running","package started"); ck(pg.get_by_label("File Station").count()==0,"no switch where DSM forbids it"); back()
    B("Контейнеры").click(); pg.locator(".spage .row",has_text="jellyfin").wait_for(); shot("05dock"); pg.locator("input[aria-label='test-db']").click(); W(300); ck(M.DC["test-db"][1]=="running","container started")
    pg.locator(".spage .row",has_text="jellyfin").click(); T("GET /health").wait_for(); W(3300); shot("05cont"); n1=pg.locator(".clog div").count(); ck(pg.evaluate("(e=>e.scrollHeight-e.scrollTop-e.clientHeight<4)(document.querySelector('.clog'))"),"log opens at the end"); ck(n1>40,"container log grows by itself: %d"%n1); pg.get_by_label("Фильтр журнала").fill("slow"); W(900); ck(all("slow" in x for x in pg.locator(".clog div").all_inner_texts()),"log filter"); B("Перезапустить").click(); pg.locator(".sh .btn.del").click(); W(300); ck(("SYNO.Docker.Container","restart") in M.LOG,"container restarted after a question"); back(); back()
    B("Процессы").click(); T("synofoto-face").wait_for(); shot("05proc"); back()
    B("Загрузки").first.click() if 0 else pg.locator(".acts8 button",has_text="Загрузки").click(); T("ubuntu-26.04").wait_for(); shot("05loads"); T("Лекции").click(); W(200); B("Продолжить").click(); W(400); ck(M.DT[1]["status"]=="downloading","download resumed"); B("Новая загрузка").click(); W(200); B("По ссылке").click(); W(250); pg.get_by_label("Ссылка или magnet").fill("magnet:?xt=urn:btih:abc,1&dn=x"); pg.get_by_label("Папка").fill("/video/Кино"); pg.locator(".sh .btn.go").click(); W(500); q=[x for x in M.QS if x[0]=="DownloadStation.Task" and x[1]=="create"][-1][2]; ck(q["uri"]=="magnet:?xt=urn:btih:abc%2C1&dn=x" and q["destination"]=="video/Кино","magnet sent whole, folder without the slash"); back()
    B("Сеансы").click(); T("192.168.1.44").wait_for(); W(400); shot("05conn"); ck(pg.evaluate("[...document.querySelectorAll('.spage .row .mt')].every(e=>e.scrollWidth<=e.clientWidth)") and "Вход: 21 декабря" in pg.locator(".spage").inner_text() and "LONGNAME" in pg.locator(".spage").inner_text(),"sessions are shown whole"); pg.locator(".spage .row",has_text="Кто входил").click(); W(500); ck("Неверное имя или пароль" in pg.locator(".spage").last.inner_text(),"and lead to who signed in"); back(); W(200); ck(pg.locator(".spage").count()==1,"back to the sessions"); back(); B("Журнал").click(); T("Drive 10 S.M.A.R.T").wait_for(); shot("06log"); back()
    pg.locator("#list").evaluate("e=>e.scrollTop=9999"); shot("07nas2"); B("Настройки").click(); W(200); pg.locator(".sh .opt",has_text="Питание").click(); W(300); pg.locator(".sh .opt.bad").last.click(); shot("08power"); pg.locator(".sh .btn.del").click(); W(400); ck(M.DOWN==[("shutdown","true")],"shutdown only after a question"); shot("09off"); B("Разбудить").click(); W(100); ck(st["calls"][-1]==("wake",{"macs":["00-11-32-AA-BB-CC"]}),"wake on LAN"); ck("Будим" in pg.locator(".sh").last.inner_text(),"and the answer is waited for"); back(); W(250); B("Повторить").click(); W(500)
    B("Настройки").click(); W(200); pg.locator(".sh .opt",has_text="О системе").click(); T("Core i3").wait_for(); B("Проверить обновление").click(); T("последняя версия").wait_for(); ck(True,"about and update check"); back(); W(400); ck("Питание" in pg.locator(".sh").last.inner_text(),"back to the settings"); back()
    pg.locator("#list").evaluate("e=>e.scrollTop=9999"); B("Терминал").click(); T("Первое подключение").wait_for(); W(250); shot("09key"); B("Доверять").click(); W(400)
    ev("tty","\x1b[1;32manna@SA6400\x1b[0m:\x1b[1;34m~\x1b[0m$ df -h\r\nFilesystem         Size  Used Avail Use% Mounted on\r\n/dev/md0           7.9G  1.9G  5.9G  25% /\r\n/dev/vg1/volume_1   13T  7.0T  5.7T  56% /volume1\r\n/dev/vg2/volume_2   15T   14T  1.1T  93% /volume2\r\n\x1b[1;32manna@SA6400\x1b[0m:\x1b[1;34m~\x1b[0m$ "); W(300); shot("09term"); ck("volume_1" in pg.locator(".xterm-rows").inner_text(),"terminal draws"); ck("ttyAck" in [c[0] for c in st["calls"][-6:]],"output is paced")
    k_=len(st["calls"]); pg.keyboard.type("uptime"); pg.keyboard.press("Enter"); W(300); ck("".join(a["s"] for n,a in st["calls"][k_:] if n=="ttyIn")=="uptime\r","command sent, see run_typing.py"); B("Ctrl+C").click(); W(60); ck(("ttyIn",{"s":"\x03"}) in st["calls"][-4:],"Ctrl+C"); back(); ck(any(c[0]=="sshEnd" for c in st["calls"][-6:]),"back closes the session"); W(200)
    pg.locator(".acts8 button",has_text="Уведомления").click(); W(300); ck(until(pg,lambda:pg.locator(".said").count()==4,3000),"received notifications: those of DSM"); B("Настроить").click(); pg.get_by_label("Следить за состоянием").click(); W(200); ck(WT["on"],"alerts on"); shot("09watch"); back(); W(200); back()
    # DSM settings
    GO=lambda:pg.locator(".sh .btn.go,.sh .btn.del").last.click()
    O=lambda n:pg.locator(".spage").first.locator(".opt",has_text=n).first
    def field(n): return pg.locator(".sh label",has_text=n).locator("input,select").first
    def F_(n): return pg.locator(".spage label",has_text=n).locator("input").first
    pg.locator("#list").evaluate("e=>e.scrollTop=9999"); shot("40nas"); B("Настройки DSM").click(); W(300); shot("41dsm"); ck(pg.locator(".spage .opt").count()>=30,"settings catalogue: %d"%pg.locator(".spage .opt").count())
    O("SSH и Telnet").click(); T("Порт SSH").wait_for(); F_("Служба SSH").click(); F_("Порт SSH").fill("0"); W(100); B("Сохранить").click(); ck(T("порт от 1 до 65535").is_visible(),"bad port refused"); F_("Порт SSH").fill("2222"); shot("42ssh"); B("Сохранить").click(); W(250); shot("43confirm"); ck(T("Служба SSH: выкл → вкл; Порт SSH: 22 → 2222").is_visible(),"changes are listed first"); GO(); T("Сохранено и проверено").wait_for(); ck(M.CONF["Core.Terminal"]["ssh_port"]==2222 and M.CONF["Core.Terminal"]["enable_ssh"] and M.CONF["Core.Terminal"]["ssh_cipher"]==["a","b"],"SSH settings applied, the rest untouched"); ck(pg.evaluate("T.port")==2222,"terminal takes the new port"); pg.evaluate("T.port=22"); back()
    O("SNMP").click(); T("Остальные параметры").click(); F_("stuck").click(); B("Сохранить").click(); W(250); GO(); T("не изменил: stuck").wait_for(); ck(True,"a change the NAS ignored is reported"); back()
    O("Правила паролей").click(); T("Наименьшая длина").wait_for(); F_("Наименьшая длина").fill("12"); shot("44pw"); B("Сохранить").click(); W(250); GO(); T("Сохранено и проверено").wait_for(); ck(M.CONF["Core.User.PasswordPolicy"]["strong_password"]["min_length"]==12 and M.CONF["Core.User.PasswordPolicy"]["strong_password"]["mixed_case"],"nested value applied"); back()
    O("Общие папки").click(); T("Копии").wait_for(); shot("45shares"); B("Новая общая папка").click(); W(250); field("Имя").fill("Чеки"); shot("46newshare"); GO(); pg.locator(".spage .row",has_text="Чеки").wait_for(); x=M.SH[-1]; ck(x["vol_path"]=="/volume_1" or x["vol_path"].startswith("/volume"),"folder created: "+x["vol_path"]); W(300)
    pg.locator(".spage .row",has_text="Чеки").click(); W(200); B("Права доступа").click(); T("Запрет всегда").wait_for(); shot("47rights"); pg.locator(".spage .row",has_text="anna").click(); W(200); B("Только чтение").click(); W(500); ck(M.PERM[("Чеки","local_user","anna")]["is_readonly"] is True,"rights changed"); back(); W(100)
    B("Удалить").click(); W(250); field("Имя").fill("чеки"); GO(); ck(T("Имя не совпадает").is_visible() and len(M.SH)==4,"deleting needs the exact name"); field("Имя").fill("Чеки"); GO(); W(500); ck(len(M.SH)==3,"folder deleted"); back()
    O("Пользователи").click(); T("Планшет").wait_for(); shot("48users"); B("Новый пользователь").click(); W(250); shot("49newuser"); field("Имя").fill("pavel"); GO(); ck(T("Введите пароль").is_visible(),"no user without a password"); field("Пароль").fill("Qwe-12345"); field("Группа семья").click(); GO(); pg.locator(".spage .row",has_text="pavel").wait_for(); W(400); ck("pavel" in M.GR["семья"],"user created and put into a group"); ck([q for q in M.QS if q[0]=="Core.User" and q[1]=="create"][-1][2]["password"]=="Qwe-12345","password sent as typed")
    pg.locator(".spage .row",has_text="otp").click(); W(200); ck(pg.locator(".sh .opt").count()==1,"own account cannot be switched off or deleted"); back(); back()
    O("Сертификаты").click(); T("nas.example").wait_for(); shot("50certs"); pg.locator(".spage .row",has_text="Старый").click(); W(200); B("Сделать основным").click(); W(250); GO(); W(500); ck(M.CE[1]["is_default"],"default certificate changed"); pg.locator(".spage .row",has_text="nas.example").click(); W(200); B("Для чего используется").click(); T("DSM Desktop Service").wait_for(); pg.locator(".spage .row",has_text="DSM Desktop").click(); W(200); pg.locator(".sh .opt",has_text="Старый").click(); W(250); GO(); W(500); ck(len(M.CE[1]["services"])==1 and not M.CE[0]["services"],"service moved to another certificate"); back()
    B("Добавить сертификат").click(); W(200); B("Из файлов").click(); W(200); B("Закрытый ключ").click(); ev("picked",[{"id":31,"name":"privkey.pem","size":1700}]); pg.locator(".sh .opt").nth(1).click(); ev("picked",[{"id":32,"name":"cert.pem","size":1900}]); W(100); shot("51certfiles"); GO(); W(300); c=[x for x in st["calls"] if x[0]=="certImport"][-1][1]; ck((c["key"],c["cert"],c["inter"])==(31,32,None) and pg.evaluate("S.pickTo")is None,"certificate files sent, upload screen untouched"); W(200); back()
    O("Обратный прокси").click(); T("Правил нет").wait_for(); B("Новое правило").click(); W(250); field("Имя узла снаружи").fill("media.example"); field("Порт внутри").fill("8096"); GO(); W(500); ck(M.PX[0]["backend"]["port"]==8096 and M.PX[0]["frontend"]["protocol"]==1,"proxy rule created"); shot("52proxy"); back()
    O("Планировщик задач").click(); T("Очистка корзины").click(); W(200); pg.locator(".sh .opt",has_text="Выключить").click(); W(500); ck(M.TASKS[0]["enable"] is False,"task switched off"); back()
    O("Группы").click(); T("семья").click(); W(200); pg.locator(".sh .opt",has_text="Участники").click(); W(400); F_("otp").click(); W(500); ck("otp" in M.GR["семья"],"group member added"); back(); back()
    O("ИБП").click(); T("такого раздела нет").wait_for(); ck(True,"missing section explained"); back(); back(); W(100); ck(pg.locator(".spage").count()==0,"back leaves the settings")
    # search
    B("Поиск").click(); W(200); shot("53find"); Q=pg.locator(".spage .find"); Q.fill("порт"); W(100); shot("54find"); n=[x.split("\n")[0] for x in pg.locator(".spage .opt span").all_inner_texts()]; ck("Порты DSM и HTTPS" in n and "Порт SSH" in n,"search: ports"); Q.fill("сертификат"); W(80); pg.keyboard.press("Enter"); T("nas.example").wait_for(); ck(True,"search opens a setting"); back(); B("Поиск").click(); Q.fill("докер"); W(80); pg.keyboard.press("Enter"); T("jellyfin").first.wait_for(); ck(True,"search opens a function"); back(); B("Поиск").click(); Q.fill("смета"); W(80); pg.locator(".spage .opt",has_text="в файлах").click(); T("Смета на").first.wait_for(); ck(True,"search finds files from another tab"); back(); W(300)
    wd=set()
    for x in ("NAS","Файлы","Фото","Передачи"): D(x).click(); W(250); wd.add((round(pg.locator(".caps").bounding_box()["width"]),pg.locator(".caps button").count()))
    ck(len(wd)==1,"bar is the same on every tab: %s"%wd)
    # notes
    D("Заметки").click(); T("Грядки на даче").wait_for(); shot("60notes"); ck(pg.locator(".ncard").count()==15,"notes listed"); T("Грядки на даче").click(); pg.locator(".nbody b").wait_for(); W(200); shot("61note"); ck(pg.locator(".nchk").count()==2 and pg.evaluate("[...document.querySelectorAll('.nchk')].map(x=>x.checked).join()")=="false,true","checklist shown")
    pg.locator(".nchk").first.click(); W(2100); c=M.NT["1_n1"]["content"]; ck(c.count("checkbox-checked")==2 and "<h2>Телефон мастера</h2>" in c and "data-src" not in c and 'type="image"' in c,"tick saved, the rest of the text intact"); ck(T("Сохранено").is_visible(),"save status")
    pg.locator(".nbody").click(); pg.keyboard.press("Control+End"); pg.keyboard.type(" готово"); W(100); back(); W(400); ck("готово" in M.NT["1_n1"]["content"],"closing saves at once"); pg.wait_for_function("!localStorage.getItem('nc:'+S.cur+':d:1_n1')"); ck(True,"draft cleared")
    T("Список дисков").click(); pg.locator(".nbody img[src]").wait_for(); W(300); shot("62note"); ck(pg.evaluate("window.pwned")is None and pg.locator(".nbody script").count()==0 and pg.locator(".nbody [onerror]").count()==0 and pg.locator(".nbody a[href]").count()==0,"nothing in a note can run"); ck(pg.locator("#list").count()==1,"ids inside a note do not clash with the app"); ck(pg.locator(".npage .row",has_text="Гарантия.pdf").count()==1,"attachment listed")
    M.NT["1_n2"]["ver"]="other"; M.NT["1_n2"]["content"]="<div>с компьютера</div>"; pg.locator(".nbody td").first.click(); pg.keyboard.type("мои правки "); T("изменили на другом устройстве").wait_for(); W(250); shot("63clash"); ck("с компьютера" in M.NT["1_n2"]["content"],"a newer version is never overwritten"); B("Обе").click(); W(900); ck(any("мои правки" in x["content"] for x in M.NT.values()) and "с компьютера" in M.NT["1_n2"]["content"],"both versions kept"); back()
    OFF[0]=True; pg.evaluate("window._n=native; 0"); st["noset"]=True; T("Грядки на даче").click(); T("Копия без связи").wait_for(); ck(T("Телефон мастера").is_visible(),"a note read before opens without a connection"); back(); OFF[0]=False; st["noset"]=False
    pg.evaluate("{const o=polkaNative.call;polkaNative.call=(i,m,a)=>m==='set'&&/NoteStation.Note\"/.test(a)&&/\"create\"/.test(a)&&window.slow?setTimeout(()=>o(i,m,a),5000):o(i,m,a);window.slow=1}"); t0=time.time(); B("Новая заметка").click(); pg.wait_for_function("document.activeElement.className==='ntitle'"); t1=time.time()-t0; ck(t1<1,"editor opens at once though the NAS needs 5 s: %.2f s"%t1); nn=len(M.NT); back(); W(300); ck(len(M.NT)==nn,"an empty note is not created")
    B("Новая заметка").click(); pg.keyboard.type("Медленная"); pg.keyboard.press("Enter"); pg.keyboard.type("раз"); W(2500); pg.keyboard.type(" два"); back(); T("Ещё не на NAS").wait_for(); shot("64wait"); T("Медленная").click(); pg.locator('.nbody',has_text='раз два').wait_for(timeout=15000); W(600); x=[v for v in M.NT.values() if v["title"]=="Медленная"]; ck(len(x)==1 and "раз два" in x[0]["content"],"typing during creation is kept, one note only"); back(); pg.evaluate("window.slow=0")
    OFF[0]=True; st["noset"]=True; B("Новая заметка").click(); pg.keyboard.type("Без сети"); W(1800); back(); W(300); ck(T("Ещё не на NAS").is_visible(),"note written offline stays in the list"); OFF[0]=False; st["noset"]=False; pg.evaluate("notesLoad()"); W(1200); ck(sum(v["title"]=="Без сети" for v in M.NT.values())==1 and pg.get_by_text("Ещё не на NAS").count()==0,"and goes to the NAS later, once")
    B("Новая заметка").click(); pg.locator(".ntitle").wait_for(); W(500); pg.locator(".ntitle").fill("Купить"); pg.locator(".ntitle").press("Enter"); B("Пункт с галочкой").click(); pg.keyboard.type("фильтр"); until(pg,lambda:any(v["title"]=="Купить" and "фильтр" in v["content"] for v in M.NT.values()),4000); x=[v for v in M.NT.values() if v["title"]=="Купить"]; ck(len(x)==1 and "фильтр" in x[0]["content"] and "syno-notestation-editor-checkbox" in x[0]["content"],"new note with a checklist"); B("Добавить фото").click(); W(100); ev("picked",[{"id":51,"name":"щиток.jpg","size":900000,"mime":"image/jpeg"}]); W(700); ck("syno-notestation-image-object" in x[0]["content"] and "фильтр" in x[0]["content"] and pg.locator(".nbody img[src^='/note']").count()==1,"photo goes into the note"); back()
    T("Пароли").click(); T("зашифрована").wait_for(); ck(True,"encrypted note explained"); back(); B("Поиск").click(); pg.locator(".find").fill("батарейку"); pg.keyboard.press("Enter"); W(500); ck(pg.locator(".ncard").count()==1,"full text search in notes"); back(); W(200)
    # several notes at once, with a slow NAS
    pg.evaluate("{const o=polkaNative.call;polkaNative.call=(i,m,a)=>m==='set'&&/NoteStation.Note\"/.test(a)&&/\"(delete|restore)\"/.test(a)&&window.slowd?setTimeout(()=>o(i,m,a),4000):o(i,m,a);window.slowd=1}")
    N=lambda:pg.locator(".ncard").count(); c0=N(); bb=pg.locator(".ncard",has_text="Рецепт шашлыка 1").first; bb.scroll_into_view_if_needed(); W(200); z=bb.bounding_box(); pg.mouse.move(z["x"]+100,z["y"]+20); pg.mouse.down(); W(600); pg.mouse.up(); ck(T("Выбрано: 1").is_visible(),"long press selects a note"); pg.locator(".ncard",has_text="Маршрут на выходные 2").click(); pg.locator(".ncard",has_text="Идеи для ремонта 3").click(); shot("68sel"); ck(T("Выбрано: 3").is_visible() and pg.locator(".npage").count()==0,"taps add to the selection"); pg.locator(".caps button",has_text="В корзину").click(); W(200); t0=time.time(); pg.locator(".sh .btn.del").click(); pg.locator(".ncard",has_text="Рецепт шашлыка 1").first.wait_for(state="detached"); t1=time.time()-t0; ck(t1<1 and N()==c0-3 and not M.NT["1_m0"]["recycle"],"three notes leave the list at once: %.2f s, the NAS still busy"%t1); pg.evaluate("notesLoad()"); W(600); ck(N()==c0-3,"a refresh meanwhile does not bring them back"); W(4000); ck(all(M.NT["1_m%d"%k]["recycle"] for k in(0,1,2)),"and are in the bin on the NAS")
    pg.locator(".ncard",has_text="Что взять в отпуск 4").click(); pg.locator(".nbody div").first.wait_for(); W(300); B("Действия с заметкой").click(); W(200); t0=time.time(); pg.locator(".sh .opt",has_text="В корзину").click(); pg.locator(".npage").wait_for(state="detached"); ck(time.time()-t0<1 and N()==c0-4,"open note deleted at once"); W(4300)
    st["noset"]=True; pg.evaluate("void toBin(['1_m4'])"); W(100); a=N(); W(4400); ck(a==c0-5 and N()==c0-4 and T("снова в списке").is_visible(),"refused deletion comes back with a reason"); st["noset"]=False
    pg.locator(".pickh").click(); W(200); pg.locator(".sh .opt",has_text="Корзина").click(); W(600); ck(N()==4,"bin shows them"); pg.locator(".pickh").click(); W(200); B("Выбрать несколько").click(); W(100); pg.locator(".ncard").nth(0).click(); pg.locator(".ncard").nth(1).click(); shot("69bin"); pg.locator(".caps button",has_text="Вернуть").click(); W(300); ck(N()==2,"restored notes leave the bin at once"); W(4300); ck(sum(M.NT["1_m%d"%k]["recycle"] for k in(0,1,2,3))==2,"two restored"); pg.locator(".pickh").click(); W(200); pg.locator(".sh .opt",has_text="Все заметки").click(); W(500); ck(N()==c0-2,"and are back in the list")
    B("Поиск").count() if 0 else None; pg.locator(".pickh").click(); W(200); B("Выбрать несколько").click(); pg.locator(".ncard",has_text="Рецепт шашлыка 5").click(); pg.locator(".caps button",has_text="Переложить").click(); W(200); pg.locator(".sh .opt",has_text="Дача").click(); W(700); ck(M.NT["1_m4"]["parent_id"]=="1_B","notes moved to another notebook"); pg.evaluate("window.slowd=0")
    ev("clip",{"text":"https://example.org/a?b=1&c=2","title":""}); W(250); shot("64clip"); B("Новая заметка").last.click() if 0 else pg.locator(".sh .opt",has_text="Новая заметка").click(); pg.locator(".nbody a").wait_for(); W(1200); ck(any('href="https://example.org/a?b=1&amp;c=2"' in v["content"] for v in M.NT.values()),"shared link becomes a note"); back()
    D("Передачи").click(); W(200); shot("65cards"); pg.locator(".pcard",has_text="Очистка").click(); W(250); shot("66free"); B("Проверить").click(); W(300); shot("66free1"); ck(T("Проверено 212 из 840").is_visible(),"check progress"); FR.update(running=False,stage="",n=812,bytes=9400000000,done=840,missing=28); ev("free",FR); W(200); shot("66free2"); B("Сразу удалить").click(); W(100); pg.locator(".spage .btn.del").click(); W(100); ck(st["calls"][-1]==("freeDelete",{"trash":False}),"Android is asked to delete"); ev("freed",{"n":500,"bytes":5e9,"left":312}); W(100); ck(st["calls"][-1][0]=="freeDelete","the rest follows"); back()
    T("Контакты").first.click() if 0 else pg.locator(".pcard",has_text="Контакты").click(); W(250); pg.locator(".spage .btn.go").click(); W(300); ck(T("контактов: 318").first.is_visible() if 0 else CO["count"]==318,"contacts saved"); shot("67contacts"); back(); D("NAS").click(); W(300)
    # photos
    D("Фото").click(); pg.locator(".tile img.ok").first.wait_for(); W(500); shot("10feed"); n0=pg.locator(".tile").count(); ck(n0<200,f"20000 photos, {n0} tiles in the page"); f0=pg.locator(".tile").first.get_attribute("aria-label"); ck(f0=="IMG_90000.jpg","newest first")
    k=pg.locator(".knob").bounding_box(); pg.mouse.move(k["x"]+15,k["y"]+25); pg.mouse.down(); pg.mouse.move(k["x"]+15,k["y"]+330,steps=6); W(500); shot("11scrub"); pg.mouse.up(); W(700); ck(pg.locator(".tile").count()<250 and pg.locator(".tile img.ok").count()>8,"jump to the middle loads that part")
    pg.evaluate("F.grid.root.scrollTop=9e9"); W(900); ck(pg.locator('.tile[aria-label="IMG_70001.jpg"],.tile[aria-label="IMG_70001.mp4"]').count()==1,"last photo reachable"); pg.evaluate("F.grid.root.scrollTop=0"); W(300)
    pg.evaluate("F.grid.cols(6)"); W(500); shot("12months"); pg.evaluate("F.grid.cols(3)"); W(400)
    pg.locator(".tile").first.click(); W(600); shot("13view"); b1=pg.locator(".view .pic").bounding_box(); pg.mouse.move(300,450); pg.mouse.down(); pg.mouse.move(120,450,steps=4); pg.mouse.up(); W(500); ck(pg.locator(".view h1").inner_text()=="IMG_89999.jpg","swipe to the next photo")
    pg.locator(".view .acts button",has_text="Сведения").click(); T("OnePlus 13").wait_for(); shot("14info"); ck(T("/home/Photos/Camera").is_visible() and pg.locator(".sh .opt",has_text="Показать в папке").count()==1,"where the picture lies"); back(); pg.locator(".view .acts button",has_text="Скачать").click(); W(100); ck(st["calls"][-1][0]=="download" and st["calls"][-1][1]["items"][0]["space"]=="SYNO.Foto" and st["calls"][-1][1]["items"][0]["key"]=="89999_1","photo download request"); back(); ck(pg.locator(".view").count()==0,"back closes the viewer")
    t=pg.locator('.tile[aria-label="IMG_89995.mp4"]'); t.click(); W(300); k0=len(st["calls"]); B("Смотреть видео").click(); W(100); c0=[k for k,_ in st["calls"][k0:]]; ck("play" in c0 and "download" not in c0,"video plays without download: %s"%c0); back()
    bb=pg.locator(".tile").nth(1).bounding_box(); pg.mouse.move(bb["x"]+40,bb["y"]+40); pg.mouse.down(); W(520); pg.mouse.up(); W(100); pg.locator(".tile").nth(3).click(); W(200); shot("15psel"); ck(T("Выбрано: 2").is_visible(),"photos selected"); pg.locator(".caps button",has_text="Удалить").click(); pg.locator(".sh .btn.del").click(); W(900); ck(len(M.PHOTOS)==19998,"photos deleted after a question"); ck(pg.locator('.tile[aria-label="IMG_89999.jpg"]').count()==0,"feed refreshed")
    B("Альбомы").click(); T("Мотосезон").wait_for(); W(500); shot("16albums"); T("Мотосезон").click(); pg.locator(".tile img.ok").first.wait_for(); shot("17album"); back(); B("Люди").click(); T("Папа").wait_for(); W(400); shot("18people"); B("Лента").click(); W(400)
    B("Поиск").click(); pg.locator(".find").fill("море"); pg.keyboard.press("Enter"); pg.locator(".tile img.ok").first.wait_for(); ck(True,"photo search"); back()
    pg.evaluate("backupSheet()"); W(200); shot("19backup"); pg.locator(".sh .opt",has_text="/PhotoLibrary").click(); W(200); pg.locator(".sh .opt",has_text="Прямо в корень").click(); W(300); ck("Например: /DCIM/Camera/IMG_1.jpg" in pg.locator(".sh").last.inner_text(),"backup: straight into the root of Photos"); pg.locator(".sh .opt",has_text="Папка").first.click(); W(200); pg.locator(".sh .opt",has_text="Выбрать папку").click(); W(400); ck(pg.locator(".sh").last.locator(".opt",has_text="Назад").count()==0 and "\n/\n" in pg.locator(".sh").last.inner_text(),"backup: not above the folder of Photos"); pg.locator(".sh").last.locator(".opt",has_text="Поездки").click(); W(400); shot("19dir"); B("Складывать сюда").click(); W(300); shot("19own"); ck("Например: /Поездки/DCIM/Camera/IMG_1.jpg" in pg.locator(".sh").last.inner_text(),"backup: a folder inside"); B("По месяцам").click(); B("Включить").click(); W(200); ck(BK["dest"]=="/home/Photos/Поездки" and BK["lay"]=="date","backup: own folder is remembered"); B("В общие фото").click(); W(400); ck(BK["team"] and BK["dest"]=="","backup: another space starts with its own folder"); B("В мои фото").click(); W(300); ck(BK["on"] and BK["nas"]==CUR[0],"backup on"); BK.update(running=True,total=340,done=12,sent=12,name="IMG_2050.jpg"); ev("backup",BK); W(100); shot("20backup"); ck(T("Загружаем 13 из 340").is_visible(),"backup progress"); back(); W(300); ck(pg.locator(".bk").is_visible(),"progress strip in the feed"); BK.update(running=False); ev("backup",BK)
    B("Загрузить",exact=True).click(); W(100); ck(st["calls"][-1]==("pick",{"kind":"photos"}),"gallery opens from Photos"); ev("picked",PH); W(300); ck(T("Synology Photos").is_visible() and pg.locator(".row").count()==3,"only media goes to Photos"); shot("21upphoto"); pg.locator(".foot .btn").click(); W(200); it=[c for c in st["calls"] if c[0]=="upload"][-1][1]["items"]; ck(all(i["space"]=="SYNO.Foto" and i["dup"]=="rename" for i in it) and len(it)==3,"upload to Photos")
    # files
    D("Файлы").click(); T("Документы").click(); T("Договоры").wait_for(); shot("22files"); n=names(); ck(n.index("Файл 2.txt")<n.index("Файл 10.txt"),"natural order"); ck(any("<img" in x for x in n),"html in a file name is inert")
    B("Имя: от А до Я").click(); B("Дата").click(); shot("23sort"); B("Готово").click(); ck(names()[4]=="Смета на ремонт.xlsx","newest first, folders on top"); pg.locator("#list .chips .chip, .chips .chip").first.click(); B("Размер").click(); B("Готово").click(); W(250); shot("24size"); ck(names()[4]=="Прогулка у озера.mp4","largest first")
    T("Прогулка у озера").click(); W(100); ck(st["calls"][-1][0]=="play","video from a folder plays")
    B("PDF 3").click(); ck(len(names())==3,"type filter"); B("PDF 3").click(); B("Действия: Скан").click(); shot("25menu"); B("Создать ссылку").click(); W(200); pg.locator(".sh .btn.go").click(); T("Ссылка готова").wait_for(); ck(True,"link"); back()
    B("Действия: Скан").click(); B("Переименовать").click(); W(200); pg.get_by_label("Имя").last.fill("полис.pdf"); pg.locator(".sh .btn.go").click(); T("полис.pdf").wait_for(); ck("/Документы/полис.pdf" in M.FS,"rename"); W(200)
    r=pg.locator(".row",has_text="заметки.txt"); r.scroll_into_view_if_needed(); W(200); pg.locator("#list").evaluate("e=>e.scrollTop=9999"); W(200); bb=r.bounding_box(); pg.mouse.move(bb["x"]+100,bb["y"]+20); pg.mouse.down(); W(600); pg.mouse.up(); ck(T("Выбрано: 1").is_visible(),"release keeps selection"); pg.locator(".row",has_text="Список дисков").click(); shot("26select")
    pg.locator(".caps button",has_text="Удалить").click(); pg.locator(".sh .btn.del").click(); W(900); ck("/Документы/заметки.txt" not in M.FS,"delete")
    pg.locator("#list").evaluate("e=>e.scrollTop=0"); B("Действия: Договоры").click(); B("Хранить на телефоне").click(); W(200); shot("26off"); pg.locator(".sh .btn.go").click(); W(300); ck(OF["list"][0]["path"]=="/Документы/Договоры" and pg.locator(".box",has_text="На телефоне").count()==1,"folder kept on the phone")
    OFF[0]=True; T("Договоры").click(); T("Нет связи с NAS").wait_for(); shot("26offline"); ck(names()==["Договор.pdf"],"offline copy shown without a connection"); T("Договор.pdf").click(); W(100); ck(st["calls"][-1][0]=="offOpen","offline file opens"); ck(pg.get_by_role("button",name="Загрузить",exact=True).count()==0,"no upload while offline"); OFF[0]=False; back(); T("Квартира").wait_for()
    B("Загрузить",exact=True).click(); B("Скан документа").click(); W(300); shot("26scan0"); B("Снять").click(); W(50); ck(st["calls"][-1][0]=="scanShoot","camera opens"); ev("scanPage",{"id":"a.jpg","w":600,"h":800,"corners":[.15,.11,.83,.15,.9,.9,.1,.86]}); W(400); shot("26scan1"); c0=pg.locator(".corner").nth(0).bounding_box(); pg.mouse.move(c0["x"]+24,c0["y"]+24); pg.mouse.down(); pg.mouse.move(c0["x"]+44,c0["y"]+54,steps=3); pg.mouse.up(); ck(pg.evaluate("Z.pages[0].corners[0]")>.18,"corner can be dragged"); ev("scanPage",{"id":"b.jpg","w":600,"h":800,"corners":[.15,.11,.83,.15,.9,.9,.1,.86]}); W(200); B("Результат").click(); W(400); shot("26scan2"); pg.evaluate("__polka.back()"); W(300); ck(T("Закрыть без сохранения?").is_visible(),"pages are not lost by accident"); pg.locator(".sh .btn",has_text="Отмена").click(); W(300)
    B("Сохранить PDF").click(); W(300); pg.locator(".sh .btn.go").click(); T("К загрузке").wait_for(); W(400); c=[x for x in st["calls"] if x[0]=="scanSave"][-1][1]; ck(len(c["pages"])==2 and c["name"].endswith(".pdf") and pg.locator(".row",has_text="Скан").count()==1,"scan goes to the upload screen"); pg.evaluate("__polka.back()"); W(300)
    B("Действия: Архив").click(); B("Переместить").click(); W(300); pg.locator(".sh .opt",has_text="Дача").last.click(); W(300); B("Переместить сюда").click(); W(900); ck("/Документы/Дача/Архив писем.zip" in M.FS,"move")
    B("Загрузить",exact=True).click(); shot("27upsheet"); B("Документы и любые файлы").click(); W(100); ck(st["calls"][-1]==("pick",{"kind":"files"}),"system picker called"); ev("picked",PH); T("Уже есть на NAS").wait_for(); shot("28review"); pg.locator(".row",has_text="Двор.mp4").click(); B("Загрузить 7").click(); W(200)
    it=[c for c in st["calls"] if c[0]=="upload"][-1][1]["items"]; ns=[i["name"] for i in it]; ck({"IMG_2041 (1).jpg","Смета на ремонт (1).xlsx","Замеры (1).docx"}<=set(ns) and "Двор.mp4" not in ns,"keep both renames")
    tr=[dict(id=i+1,kind="up",name=x["name"],path=x["dest"],size=PH[i]["size"],done=0,state="wait",error="") for i,x in enumerate(it)]; tr[0]["state"]="ok"; tr[1].update(state="run",done=700000); tr[2].update(state="err",error="dsm:416"); tr[3]["state"]="skip"
    ev("transfers",{"list":tr,"active":4,"total":7}); shot("29transfers"); D("Файлы").click(); W(300); D("Файлы").click(); W(300); T("backup").click(); T("log-0.txt").wait_for(); pg.evaluate("document.querySelector('#list').scrollTop=30000"); W(500); ck(len(names())>300,"long folder fills while scrolling"); back(); T("homes").wait_for()
    B("Поиск").click(); pg.locator(".find").fill("смета"); pg.keyboard.press("Enter"); T("Смета на").wait_for(); ck(True,"file search"); back()
    pg.evaluate("mem.set('theme','light');theme()"); T("Документы").click(); T("Договоры").wait_for(); shot("30dark"); D("NAS").click(); W(600); shot("31nasdark"); D("Фото").click(); W(600); D("NAS").click(); pg.set_viewport_size({"width":320,"height":640}); W(300); shot("32small"); pg.set_viewport_size({"width":412,"height":892})
    M.NON_ADMIN[0]=True; B("Обновить").click(); T("Управление доступно").wait_for(); shot("33user"); M.NON_ADMIN[0]=False
    B("Настройки").click(); shot("34settings"); back(); pg.locator(".pickh").click(); B("Добавить NAS").click(); B("Ввести адрес").click(); pg.get_by_label("Адрес NAS").fill("http://10.8.0.5:5000"); pg.get_by_label("Логин DSM").fill("anna"); pg.get_by_label("Пароль").fill("p&ss=ё"); B("Войти").click(); W(250); pg.locator(".sh .btn.del").click(); pg.locator(".tube").first.wait_for(); T("Что ещё можно настроить").wait_for(); back(); W(250); ck(len(NAS)==2 and CUR[0]=="http://10.8.0.5:5000","second NAS added"); W(300); pg.locator(".pickh").click(); W(300); shot("35list"); B("192.168.1.10").click(); W(600); ck(CUR[0]=="https://192.168.1.10:5001","switch between NAS")
    ck(pg.evaluate("__polka.back()")==False,"back leaves the app at the root"); OFF[0]=True; B("Обновить").click(); T("NAS не отвечает").wait_for(); OFF[0]=False; B("Повторить").click(); pg.locator(".tube").first.wait_for(); ck(True,"recovers after a dropout")
    B("Настройки").click(); pg.get_by_label("Вход по отпечатку").first.click(); W(150); ck(AP["lock"],"lock on"); shot("34set2"); pg.locator(".opt",has_text="NAS в окне выбора файла").click(); W(250); ck(B("Посмотреть").count()==0,"nothing to look at while it is off"); pg.get_by_label("Показывать NAS").click(); W(200); ck(AP["docs"] and "не диск в проводнике" in pg.locator(".sh").last.inner_text(),"system Files on, and what it is"); shot("34docs"); B("Посмотреть").click(); W(150); ck(any(c[0]=="docsOpen" for c in st["calls"][-6:]),"the window can be opened at once"); B("Готово").click(); W(500); B("Адреса NAS").click(); W(250); B("Дома").click(); W(250); shot("37home"); pg.get_by_label("Адрес NAS в домашней сети").fill("192.168.1.20:5000"); pg.locator(".sh .btn.go").click(); T("без шифрования?").wait_for(); W(200); shot("38http"); pg.locator(".sh .btn",has_text="Отмена").click(); W(300); ck(not NAS[0].get("home"),"http home address only after a warning"); HM[0]="tls"; pg.locator(".sh .btn.go").click(); W(250); pg.locator(".sh .btn.del").click(); W(400); ck(NAS[0].get("home")=="http://192.168.1.20:5000","port 5000 stays 5000 even where https answers"); pg.evaluate("closeAll()"); W(250)
    B("Настройки").click(); B("Адреса NAS").click(); W(250); B("Дома").click(); W(250); ck(pg.get_by_label("Адрес NAS в домашней сети").input_value()=="http://192.168.1.20:5000","saved address shown as it is"); HM[0]="redirect:https://x"; pg.evaluate("window.__h=1"); st["redir"]=True; pg.locator(".sh .btn.go").click(); W(250); pg.locator(".sh .btn.del").click(); T("DSM сам переводит").wait_for(); ck(True,"redirect by DSM explained"); st["redir"]=False; HM[0]="tls"; pg.get_by_label("Адрес NAS в домашней сети").fill("192.168.1.20"); pg.locator(".sh .btn.go").click(); W(400); ck(NAS[0]["home"]=="https://192.168.1.20:5001","home address goes over https by itself"); pg.evaluate("closeAll()"); W(250); ev("route","home"); W(200); ck(T("домашняя сеть").is_visible(),"route shown"); ck(pg.evaluate("outside('http://192.168.1.20:5000/sharing/abc')")=="https://192.168.1.10:5001/sharing/abc","shared link points outside")
    # Wi-Fi <-> mobile: requests on the old network never answer
    pg.evaluate("{const o=polkaNative.call;polkaNative.call=(i,m,a)=>window.hang&&['api','set'].includes(m)?undefined:o(i,m,a)}")
    H=lambda v:pg.evaluate("window.hang=%d"%v)
    D("Файлы").click(); W(400); H(1); pg.evaluate("void go('/Документы')"); W(300); ck(names()==[],"folder hangs on the old network"); H(0); ev("net",True); T("Смета на").wait_for(); ck(True,"folder loads by itself after the switch")
    H(1); D("NAS").click(); pg.evaluate("N.at=0;void nasLoad()"); W(3300); H(0); n0=pg.evaluate("N.hist.length"); ev("net",True); W(4200); ck(pg.evaluate("N.hist.length")>n0 or n0==40,"live figures go on after the switch"); ck(pg.evaluate("N.err")=="","no error left on the NAS page")
    pg.locator(".acts8 button",has_text="Контейнеры").click(); pg.locator(".spage .row").first.wait_for(); back(); H(1); pg.locator(".acts8 button",has_text="Контейнеры").click(); W(300); ck(pg.locator(".spage .row").count()==0,"page hangs"); H(0); ev("net",True); pg.locator(".spage .row",has_text="jellyfin").wait_for(); ck(True,"open page loads by itself"); back()
    D("Заметки").click(); W(400); H(1); pg.evaluate("Q.list=null;Q.at=0;draw()"); W(300); H(0); ev("net",True); pg.locator(".ncard").first.wait_for(); ck(True,"notes load by themselves"); H(1); pg.evaluate("Object.keys(localStorage).filter(k=>k.includes(':n:')).forEach(k=>localStorage.removeItem(k))"); T("Грядки на даче").click(); W(300); H(0); ev("net",True); pg.locator(".nbody b").wait_for(); ck(True,"open note loads by itself"); back()
    D("Фото").click(); W(500); H(1); pg.evaluate("void photosReload()"); W(300); ck(pg.locator(".tile").count()==0,"photos hang"); H(0); ev("net",True); pg.locator(".tile img.ok").first.wait_for(); ck(True,"photos load by themselves")
    D("Файлы").click(); W(300); OFF[0]=True; pg.evaluate("void go('/Документы/Квартира')"); T("NAS не отвечает").first.wait_for(); OFF[0]=False; pg.locator(".row,.box").first.wait_for(timeout=12000) if 0 else W(7500); ck(pg.get_by_text("NAS не отвечает").count()==0,"a failed folder comes back without any event"); pg.evaluate("void go('')"); W(400); D("NAS").click(); W(300)
    # wide screens
    R=lambda s:pg.locator(".rail button[data-t]",has_text=s)
    for nm,w,hh in (("fold",856,945),("land",792,360),("tab",1280,800),("port",800,1280)):
        pg.set_viewport_size({"width":w,"height":hh}); W(400); R=lambda s:pg.locator(".rail [data-t=%s]"%s); R("nas").click(); W(500); shot("70"+nm+"_nas"); pg.locator(".acts8 button",has_text="Контейнеры").click(); pg.locator(".spage .row",has_text="jellyfin").wait_for(); W(200); shot("71"+nm+"_dock"); sp=pg.locator(".spage").bounding_box()
        if nm=="fold": ck(abs(sp["x"]-w/2)<1.5,"panes meet at the hinge")
        ck(sp["x"]>0 and pg.locator(".acts8").is_visible(),nm+": page opens on the right, the left stays"); pg.locator(".acts8 button",has_text="Журнал").click(); W(400); ck(pg.locator(".spage").count()==1,nm+": the next page replaces it"); pg.locator(".wideb",has_text="Настройки DSM").click(); W(300); pg.locator(".spage.master .opt",has_text="SSH и Telnet").click(); T("Порт SSH").wait_for(); shot("72"+nm+"_dsm"); pg.locator(".spage.master .opt",has_text="Группы").click(); W(400); ck(pg.locator(".spage").count()==2,nm+": settings list stays beside the section"); back(); back()
        R("files").click(); W(300); pg.evaluate("go('/Документы')"); T("Смета на").wait_for(); W(300); shot("73"+nm+"_files"); pg.locator("#list .row",has_text="IMG_2041").first.click(); W(500); shot("74"+nm+"_file"); ck(pg.locator(".side .prev img").count()==1 and pg.locator(".view").count()==0,nm+": file shown beside the list"); pg.locator(".prev").click(); W(300); ck(pg.locator(".view").count()==1,nm+": opened full screen"); back()
        R("notes").click(); W(400); pg.locator(".ncard",has_text="Грядки").click(); pg.locator(".nbody b").wait_for(); W(300); shot("75"+nm+"_note"); ck(pg.locator(".ncard.cur").count()==1,nm+": open note marked in the list"); R("photos").click(); W(900); shot("76"+nm+"_photo"); ck(pg.locator(".spage").count()==0,nm+": switching the section closes the page"); R("transfers").click(); W(300); shot("77"+nm+"_tr")
        R("nas").click(); W(300); mx=pg.evaluate("(e=>{e.scrollTop=140;return e.scrollTop})(document.querySelector('#list'))"); pg.locator(".acts8 button",has_text="Пакеты").dispatch_event("click"); W(400); a1=pg.evaluate("document.querySelector('#list').scrollTop"); R("notes").click(); W(300); pg.evaluate("document.querySelector('#list').scrollTop=150"); n1=pg.evaluate("document.querySelector('#list').scrollTop"); pg.locator(".ncard").nth(3).dispatch_event("click"); W(500); n2=pg.evaluate("document.querySelector('#list').scrollTop"); R("nas").click(); W(400); a2=pg.evaluate("document.querySelector('#list').scrollTop"); R("notes").click(); W(300); n3=pg.evaluate("document.querySelector('#list').scrollTop"); ck(max(mx,a1,a2)-min(mx,a1,a2)<5 and n1==n2==n3,nm+": sections keep their place %s"%[mx,a1,a2,n1,n2,n3])
        pg.evaluate("document.querySelector('.rail').style.height='150px'"); pg.evaluate("document.querySelector('.rail').scrollTop=60"); r0=pg.evaluate("document.querySelector('.rail').scrollTop"); ck(pg.evaluate("(r=>{const s=r.scrollHeight<=innerHeight;return s})(document.querySelector('.rail'))"),nm+": all sections fit without scrolling")
        o=pg.evaluate("[document.documentElement.scrollWidth,innerWidth]"); ck(o[0]<=o[1],nm+": nothing sticks out")
    pg.set_viewport_size({"width":856,"height":945}); R("notes").click(); W(300); pg.locator(".ncard",has_text="Грядки").click(); pg.locator(".nbody b").wait_for(); pg.locator(".nbody").click(); pg.keyboard.type("на сгибе "); pg.set_viewport_size({"width":412,"height":892}); W(400); ck(pg.locator(".npage").bounding_box()["x"]==0 and "на сгибе" in pg.locator(".nbody").inner_text(),"folding keeps the open note and the text"); pg.set_viewport_size({"width":412,"height":520}); W(200); ck(pg.locator(".rail").count()==0,"keyboard does not change the layout"); pg.set_viewport_size({"width":412,"height":892}); back(); W(300)
    pg.set_viewport_size({"width":1280,"height":800}); W(300); pg.keyboard.press("Control+f"); W(200); ck(pg.locator(".finder").count()==1,"Ctrl+F"); pg.keyboard.press("Escape"); W(200); ck(pg.locator(".finder").count()==0,"Esc"); pg.set_viewport_size({"width":412,"height":892}); W(300); D("NAS").click(); W(400)
    B("Настройки").click(); B("Диагностика").click(); T("Скопировать отчёт").wait_for(); shot("36diag"); ck(T("Всё работает").is_visible(),"diagnostics"); back(); W(500); back(); W(300)
    B("Настройки").click(); B("Выйти").click(); pg.locator(".login").wait_for(); ck(True,"sign out"); print("errors:",errs)
main()
