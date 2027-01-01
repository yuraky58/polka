"""Page test of 8.0: preview in the right pane, through the real relay."""
import subprocess, os
src=open('test/run_six.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg')+1],'run_six.py','exec'))
# Desktop Chromium asks before a page reads from this very device; WebView does not have that check, so it is off here too.
from playwright.sync_api import BrowserType
_l=BrowserType.launch; BrowserType.launch=lambda self,**k:_l(self,args=["--disable-features=LocalNetworkAccessChecks"],**k)
S="src/ru/polka/nas/"; J="/usr/share/java/json-android.jar"; import shutil; shutil.rmtree("/tmp/tpk",ignore_errors=True); os.makedirs("/tmp/tpk") # never yesterday's classes
subprocess.run(["javac","-nowarn","-encoding","UTF-8","-cp",J,"-d","/tmp/tpk"]+[S+k+".java" for k in "Stream Syno Rr Immich Near Quick Throttle Errors Say".split()]+["test/ru/polka/nas/PeekServer.java"],check=True,capture_output=True)
R=subprocess.Popen(["java","-cp","/tmp/tpk:"+J,"ru.polka.nas.PeekServer"],stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,text=True); PL=[]; PH=[]
def ask(l): R.stdin.write(l+"\n"); R.stdin.flush(); return R.stdout.readline().strip()
real=handle; MAP={"Кино.webm":"a.webm","Немое.webm":"mute.webm","Плохое.mkv":"bad.mkv","Песня.ogg":"b.ogg"}
def handle(page,m,a):
    if m in("peek","peekOff"): st["calls"].append((m,a))
    if m=="peek": PH.append(a); (None if a["phone"] else PL.append(a["item"]["path"])); return ask(os.path.abspath("test/media/"+MAP[a["item"]["name"]]))
    if m=="peekOff": PL.append("off"); ask("off"); return None
    if m=="play": st["calls"].append((m,a)); return None
    return real(page,m,a)
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    for n in MAP: M.add("/Документы/"+n,False,3000000,1)
    login(pg); pg.set_viewport_size({"width":1280,"height":800}); W(300); E=pg.evaluate; E("mem.set('skin','ice');S.players=[{p:'org.videolan.vlc',n:'VLC'}];theme();draw()"); E("window.REF=1;setInterval(()=>{const v=PK.el;if(window.REF&&v&&v.told&&!v.sent){v.sent=1;__polka.ev('peek',{id:PK.id,e:'error',why:'1/-1004'})}},40)"); E("tab('files')"); W(200); E("go('/Документы')"); until(pg,lambda:pg.locator("#list .row",has_text="Кино.webm").count(),3000)
    row=lambda n:pg.locator("#list [data-k]",has_text=n).first; pv=lambda:pg.locator(".side .prev"); at=lambda:E("PK.el?PK.el.currentTime:-1"); on=lambda:E("!!PK.el&&!PK.el.paused")
    row("Кино.webm").click(); W(200); ck(pv().count()==1 and not PL and pg.locator(".side video").count()==0,"a chosen film shows a picture and reads nothing"); pv().click(); until(pg,lambda:at()>.4,5000); ck(at()>.4 and on() and E("PK.el.videoWidth")==640,"plays in the pane %s"%at()); W(200); pg.screenshot(path="/tmp/s/pk1.png")
    t=at(); E("PK.el.mark=7;for(let i=0;i<5;i++)draw()"); W(400); ck(on() and E("PK.el.mark")==7 and at()>t,"goes on when the page is drawn anew"); n=len(PL)
    r=pg.locator(".pkc input"); r.evaluate("e=>{e.value=800;e.dispatchEvent(new Event('input'));e.dispatchEvent(new Event('change'))}"); until(pg,lambda:at()>31.5 and on(),4000); ck(at()>31.5 and len(PL)==n,"seeks at once %s"%at()); until(pg,lambda:E("!document.querySelector('.pk').classList.contains('busy')"),2000)
    pv().click(); W(100); ck(not on(),"a tap pauses"); t=at(); pg.locator(".side .btn.go").click(); W(150); m,a=[x for x in st["calls"] if x[0]=="play"][-1]; ck(m=="play" and a["player"]=="org.videolan.vlc" and abs(a["at"]/1000-t)<1.1,"VLC goes on from the same place"); 
    row("Песня.ogg").click(); W(200); ck(PL[-1]=="off" and E("PK.el")is None,"another file stops the one before"); pv().click(); until(pg,lambda:at()>.3,4000); ck(at()>.3 and pg.locator(".pk.snd").count()==1 and "1:00" in pg.locator(".pkt").inner_text(),"sound"); pg.screenshot(path="/tmp/s/pk2.png")
    E("tab('photos')"); W(300); ck(not on() and PL[-1]=="off","another section stops it"); E("tab('files')"); W(300)
    row("Плохое.mkv").click(); W(150); pv().click(); until(pg,lambda:pg.locator(".pkn:visible").count(),4000); ck("не открылся" in pg.locator(".pkn").inner_text() and "busy" not in pg.locator(".pk").get_attribute("class"),"says when it cannot"); pg.screenshot(path="/tmp/s/pk3.png")
    row("Немое.webm").click(); W(150); pv().click(); until(pg,lambda:pg.locator(".pkn:visible").count(),6000); ck("Звука не слышно" in pg.locator(".pkn").inner_text(),"warns when there is no sound")
    pg.set_viewport_size({"width":412,"height":892}); W(300); E("S.look=null;draw()"); W(100); E("menu(S.items.find(f=>f.name==='Кино.webm'))"); pg.locator(".opt",has_text="Предпросмотр").click(); until(pg,lambda:at()>.3,4000); W(200); ck(at()>.3 and on(),"on a phone it opens in a sheet"); pg.screenshot(path="/tmp/s/pk4.png"); back(); W(300); ck(E("PK.el") is None,"closing the sheet stops it"); ck(not [e for e in errs if "404" not in e],f"no script errors {errs[:2]}")
    # ---- played by the phone: the page only draws the buttons and says where the picture lies
    E("window.REF=0"); pg.set_viewport_size({"width":1280,"height":800}); W(300); E("S.look=null;draw()"); st["calls"].clear(); PH.clear(); C=lambda m:[a for n,a in st["calls"] if n==m]; tell=lambda **k:ev("peek",dict(dict(id=E("PK.id"),w=1920,h=800,dur=60000),**k)); row("Кино.webm").click(); W(150); pv().click(); W(300)
    ck(PH and PH[-1]["phone"] and PH[-1]["film"],"the phone is asked first"); q=E("devicePixelRatio"); b={i:x*q for i,x in pg.locator(".pkv").bounding_box().items()}; r=C("peekAt")[-1]["r"]; ck(abs(r[0]-b["x"])<2 and abs(r[1]-b["y"])<2 and abs(r[2]-b["width"])<2 and abs(r[3]-b["height"])<2 and r[6]==1,"the picture gets the place of the pane %s"%r); print([x["r"] for x in C("peekAt")]); W(500); z=len(C("peekAt")); W(500); ck(len(C("peekAt"))==z,"at rest the place is not told on every frame"); order=[n for n,a in st["calls"] if n in("peek","peekAt")]; ck(order[-1]=="peekAt" and "busy" in pg.locator(".pk").get_attribute("class"),"the place is told again after the file is open")
    tell(e="ready",on=False,at=0); tell(e="play",on=True,at=0); tell(e="lit",on=True,at=40); tell(e="time",on=True,at=5000); W(100); ck(on() and "0:05 / 1:00" in pg.locator(".pkt").inner_text() and "busy" not in pg.locator(".pk").get_attribute("class") and pg.locator(".pkn:visible").count()==0,"time and state come from the phone"); pg.screenshot(path="/tmp/s/pk5.png")
    n=len(C("peekAt")); E("acts('Меню','',[['x','Раз','',()=>{}]])"); W(500); E("1"); ck(len(C("peekAt"))>n and C("peekAt")[-1]["r"][6]==0 or pg.locator(".sh").bounding_box()["x"]>b["x"]+b["width"] or pg.locator(".sh").bounding_box()["y"]>b["y"]+b["height"],"hides under a sheet"); back(); W(400); ck(C("peekAt")[-1]["r"][6]==1,"comes back")
    E("document.body.append(h('div',{id:'cov',style:{position:'fixed',inset:'0','z-index':99}}))"); W(200); ck(C("peekAt")[-1]["r"][6]==0,"hides under anything that lies over it"); E("document.querySelector('#cov').remove()"); W(200); ck(C("peekAt")[-1]["r"][6]==1,"comes back from there"); E("finder()"); W(400); ck(C("peekAt")[-1]["r"][6]==1,"stays beside a page that does not cover it"); back(); W(300); ck(E("getComputedStyle(document.querySelector('.pkv img')).opacity")=="1","a picture while it loads")
    pv().click(); W(100); ck(C("peekDo")[-1]["do"]=="pause" and not on(),"pause goes to the phone"); tell(e="pause",on=False,at=5100); pg.locator(".pkc input").evaluate("e=>{e.value=500;e.dispatchEvent(new Event('input'));e.dispatchEvent(new Event('change'))}"); W(100); ck([C("peekDo")[-1][q] for q in("do","to")]==["seek",30000],"seek goes to the phone"); pg.locator(".side .btn.go").click(); W(150); ck(C("play")[-1]["at"]==30000,"VLC goes on from there")
    k0=E("PK.id"); tell(e="facts",lit=False,has=True,soft=False,on=True,at=9000,say="video/hevc c2.x, 1920x800"); W(300); ck(E("PK.id")==k0+1 and PH[-1]["phone"] and PH[-1]["soft"] and PH[-1]["at"]==9000 and pg.locator(".side .pk").count()==1,"decoded but not seen: shown the other way, same place"); tell(e="ready",on=False,at=0); tell(e="play",on=True,at=9000); tell(e="lit",on=True,at=9100); tell(e="facts",lit=True,has=True,soft=True,on=True,at=12000,say="video/hevc ok"); W(100); ck(E("PK.id")==k0+1 and E("getComputedStyle(document.querySelector('.pkv img')).display")=="none" and E("mem.get('pksoft')"),"stays, and is remembered"); ck("c2.x" in E("PK.past") and "hevc ok" in E("PK.why"),"both tries are in the report")
    ev("peek",dict(id=1,e="error",why="old")); W(100); ck(E("!!PK.el.told"),"news about an older file is ignored"); tell(e="mute",on=True); W(50); ck("Звук в этом файле" in pg.locator(".pkn").inner_text(),"sound it cannot decode"); tell(e="facts",lit=False,has=False,soft=True,on=True,at=7000,say="video/mpeg2 без декодера"); until(pg,lambda:E("PK.el.tagName")=="VIDEO" and at()>=7,5000); ck(at()>=7 and not PH[-1]["phone"],"refused by the phone: the page goes on from the same place"); ck("не декодируется" in E("PK.why") and E("PK.nov")=="mpeg2" and "работает" in E("PK.why"),"the report knows why")
    l=[a["n"] for a in C("peekAt")+C("peekDo")]; ck(len(set(l))*2==len(l) and min(l)>0,"every order is numbered, late ones can be told")
    def begin(n,vid=True): E("tab('files');if(S.path!=='/Документы')go('/Документы')"); until(pg,lambda:pg.locator("#list .row",has_text=n).count(),3000); E("S.look=null;draw()"); row(n).click(); W(150); pv().click(); W(200); tell(e="ready",on=False,at=0); tell(e="play",on=True,at=0); tell(e="lit",on=True,at=10); return E("PK.id")
    off=lambda k:(W(200),E("PK.el")is None and any(a["id"]==k for a in C("peekOff")))[1]
    for n in ("Кино.webm","Песня.ogg"):
        for how,js in (("another section","tab('photos')"),("the NAS page","tab('nas')"),("another folder","go('')"),("another file","S.look='/Документы/Маршрут.docx';draw()"),("a narrow screen",None)):
            k=begin(n); E("for(let i=0;i<4;i++)draw()"); W(80); ck(E("PK.id")==k and E("!!PK.el"),n+" stays when drawn anew")
            if js: E(js)
            else: pg.set_viewport_size({"width":412,"height":892})
            ck(off(k),n+" is taken down: "+how)
            if not js: W(200); pg.set_viewport_size({"width":1280,"height":800}); W(300)
    for w,h in ((915,412),(1280,800),(412,892)):
        for vw,vh in ((1920,800),(1920,1080),(1080,1920)):
            pg.set_viewport_size({"width":w,"height":h}); W(250)
            if w>500: begin("Кино.webm")
            else: E("closeAll();tab('files');if(S.path!=='/Документы')go('/Документы')"); W(300); E("menu(S.items.find(f=>f.name==='Кино.webm'))"); pg.locator(".opt",has_text="Предпросмотр").click(); W(300); tell(e="ready",on=False,at=0); tell(e="play",on=True,at=0); tell(e="lit",on=True,at=10)
            tell(e="size",on=True,w=vw,h=vh); W(250); r=C("peekAt")[-1]["r"]; c=E("(()=>{const f=document.querySelector('.pk'),b=f.getBoundingClientRect(),q=devicePixelRatio;return[b.left*q,b.top*q,b.width*q,b.height*q,parseFloat(getComputedStyle(f).borderTopLeftRadius)*q,getComputedStyle(f).backgroundColor]})()")
            k=min(r[2]/vw,r[5]/vh); x0=r[0]+(r[2]-vw*k)/2; y0=r[4]+(r[5]-vh*k)/2; dx=c[4]-(x0-c[0]); dy=c[4]-(y0-c[1]); ck((dx<=0 or dy<=0 or (dx*dx+dy*dy)**.5<=c[4]+1) and x0+vw*k<=c[0]+c[2] and y0+vh*k<=c[1]+c[3] and c[5]=="rgb(0, 0, 0)" and r[6]==1,"%dx%d: a %dx%d film stays inside the round frame, frame %dx%d"%(w,h,vw,vh,c[2],c[3]))
            if vw==1920 and vh==800: pg.screenshot(path="/tmp/s/fr%d.png"%w)
            E("closeAll();S.look=null;draw()"); W(150)
    pg.set_viewport_size({"width":1280,"height":800}); W(300)
    k=begin("Кино.webm"); back(); W(200); E("tab('notes')"); ck(off(k),"back and away")
    pg.set_viewport_size({"width":412,"height":892}); W(300); E("closeAll();tab('files')"); E("go('/Документы')"); W(300); E("menu(S.items.find(f=>f.name==='Кино.webm'))"); pg.locator(".opt",has_text="Предпросмотр").click(); W(300); k=E("PK.id"); tell(e="ready",on=False,at=0); tell(e="play",on=True,at=0); back(); ck(off(k),"closed sheet takes it down"); n0=len(C("peekAt")); W(400); ck(len(C("peekAt"))==n0,"and nothing is told afterwards"); pg.set_viewport_size({"width":1280,"height":800}); W(200)
    ck(not [e for e in errs if "404" not in e],"no script errors at the end")
main(go); R.kill()
