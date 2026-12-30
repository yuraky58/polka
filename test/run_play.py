"""Page test of 8.37: what opens a film, the strip of what plays above every page with its buttons, names of tracks that stay, a service with a long trouble."""
import json; src=open('test/run_new.py',encoding='utf-8').read(); exec(compile(src[:src.index('def go(pg')],'run_new.py','exec'))
real8=handle; PL=[]; ALL=[dict(p="org.videolan.vlc",n="VLC"),dict(p="com.mxtech.videoplayer.ad",n="MX Player"),dict(p="is.xyz.mpv",n="mpv")]
def handle(page,m,a):
    if m in("arr","arrText","arrGet"): raise Exception("arr:away")
    if m=="players": return list(PL)
    if m in("play","arrPlay"): st["calls"].append((m,a)); return None
    return real8(page,m,a)
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    pg.set_default_timeout(6000); login(pg); E=pg.evaluate; S=lambda n:pg.screenshot(path="/tmp/s/%s.png"%n); sh=lambda:pg.locator(".sh").last; pg.set_viewport_size({"width":360,"height":790}); E("mem.set('skin','flow');theme();tab('nas')"); W(500); u=lambda f,ms=5000:until(pg,f,ms)
    # ---- what opens a film
    last=lambda:[c[1] for c in st["calls"] if c[0]=="play"][-1]; cnt=lambda:len([1 for c in st["calls"] if c[0]=="play"]); film="play({path:'/Видео/a.mkv',name:'a.mkv'},61000)"
    def run(): n=cnt(); E("void "+film); u(lambda:cnt()>n); return last()
    E("S.players=[]"); ck(run()["player"]=="","nothing installed: the player of Polka"); E("S.players=%s"%json.dumps(ALL)); PL[:]=ALL
    ck(run()["player"]=="org.videolan.vlc" and last()["at"]==61000,"as before 8.37: VLC, from the same place"); E("mem.set('vlc',false)"); ck(run()["player"]=="","who had the switch off keeps the player of Polka"); E("localStorage.removeItem('vlc')")
    E("settings()"); W(300); r=pg.locator(".sh .opt",has_text="Чем открывать видео"); ck("VLC" in r.inner_text(),"in the settings: "+r.inner_text().replace("\n",": ")); r.scroll_into_view_if_needed(); S("pl0"); r.click(); u(lambda:"mpv" in sh().inner_text()); W(300); ck(all(x in sh().inner_text() for x in("Плеер Polka","VLC","MX Player","mpv","Спрашивать каждый раз")) and sh().locator("[aria-pressed=true]").inner_text().startswith("VLC"),"all that there are, the present one is marked"); S("pl1"); sh().locator(".opt",has_text="mpv").click(); W(300); ck(run()["player"]=="is.xyz.mpv","chosen: mpv")
    E("void playerSheet()"); u(lambda:"mpv" in sh().inner_text()); W(200); sh().locator(".opt",has_text="Спрашивать").click(); W(300); n=cnt(); E("void "+film); u(lambda:"Чем открыть" in sh().inner_text()); W(200); ck(cnt()==n and "Спрашивать" not in sh().inner_text(),"asked first"); S("pl2"); sh().locator(".opt",has_text="MX Player").click(); u(lambda:cnt()>n); ck(last()["player"]=="com.mxtech.videoplayer.ad" and last()["at"]==61000,"then opened in the chosen one, from the same place"); n=cnt(); E("void "+film); u(lambda:pg.locator(".sh").count()); W(200); back(); W(300); ck(cnt()==n,"changed one's mind: nothing opens")
    E("mem.set('player','is.xyz.mpv')"); ev("noplayer","is.xyz.mpv"); W(100); ck(E("playerSet()")=="" and "плеера" in pg.locator("#toast").inner_text(),"a player that is gone: said, and ours from now on"); E("S.players=[]"); PL.clear(); E("void playerSheet()"); u(lambda:"не нашлось" in sh().inner_text()); W(200); ck("Спрашивать" not in sh().inner_text(),"no others: said which would do"); S("pl3"); E("closeAll()")
    ck(E("[setSize({player:'is.xyz.mpv'}),SETIS.player('?'),SETIS.player(''),SETIS.player('x y'),SETIS.player('a;b.c'),SETIS.player(5)]")[1:]==[True,True,False,False,False],"a file of settings takes only names of apps")
    E("S.players=%s"%json.dumps(ALL)); n=len(st["calls"]); E("mem.set('player','is.xyz.mpv');torrPlay({id:'t'},{hash:'h'},0,'x');torrPlay({id:'t'},{hash:'h'},2,'x')"); W(300); ck(sorted([(a["index"],a["player"]) for m,a in st["calls"][n:] if m=="arrPlay"])==[(0,"org.videolan.vlc"),(2,"is.xyz.mpv")],"TorrServer: a list goes to VLC, one film where all go")
    # ---- what plays
    mus=lambda **k:ev("music",dict(dict(title="Dead",artist="Dispatched",path="/Музыка/03. Dead.flac",read=True,n=4,i=0,pos=2000,dur=270000,time=int(time.time()*1000),on=True,ready=True,shuffle=False,repeat=False,art=0),**k)); st["mus"]=dict(l=[dict(path="/Музыка/%s"%x,name=x) for x in("03. Dead.flac","06. Goddess (1).flac","06. Goddess.flac","07. Midgårdsormen.flac")],i=0)
    mini=pg.locator("#mini"); lab=lambda:[x.get_attribute("aria-label") for x in mini.locator(".ib").all()]; mus(); W(150); ck(lab()==["Предыдущая","Пауза","Следующая","Остановить музыку"],"buttons: %s"%lab()); S("pl4"); n=len(st["calls"]); mini.get_by_label("Следующая").click(); W(150); mini.get_by_label("Предыдущая").click(); W(150); ck([a["cmd"] for m,a in st["calls"][n:] if m=="musicDo"]==["next","prev"],"they do it"); mus(on=False); W(100); ck("Играть" in lab(),"paused: play"); mus(n=1); W(100); ck(lab()==["Пауза","Остановить музыку"],"one track: nothing to change to")
    mus(title="06. Goddess",artist="",read=False); W(100); ck("из 4" not in mini.inner_text(),"no other words while the tags are read"); mus()
    see=lambda:E("(()=>{const m=document.querySelector('#mini').getBoundingClientRect(),e=document.elementFromPoint(m.left+m.width/2,m.top+m.height/2);return !!e&&!!e.closest('#mini')})()")
    bad=[]
    for sk in E("Object.keys(SKINS)"):
        E("k=>{mem.set('skin',k);theme();draw()}",sk)
        for w,hh in((320,640),(360,790),(412,892)):
            pg.set_viewport_size({"width":w,"height":hh}); E("closeAll();void pkgPage()"); W(450); mus(title="Очень длинное название композиции, которое не помещается"); W(60)
            if not see(): bad.append(f"{sk} {w}: hidden")
            o=E("(()=>{const m=document.querySelector('#mini').getBoundingClientRect(),b=document.querySelector('#pbar .caps').getBoundingClientRect(),r=[...document.querySelectorAll('#mini .ib')].map(x=>x.getBoundingClientRect());return [m.bottom<=b.top+1,r.every(x=>x.right<=m.right+1&&x.width>=40&&x.height>=40),document.querySelector('#mini .txt').getBoundingClientRect().width]})()")
            if not o[0] or not o[1] or o[2]<60: bad.append(f"{sk} {w}: {o}")
            if w==360: S("plm_"+sk)
    ck(not bad,"the strip stands above a page in every theme, whole %s"%bad[:4]); E("mem.set('skin','flow');theme();draw()"); pg.set_viewport_size({"width":360,"height":790}); W(200)
    x=pg.locator(".spage>.scroll").last; x.evaluate("e=>e.scrollTo(0,1e6)"); W(300); ck(x.evaluate("e=>{const m=document.querySelector('#mini').getBoundingClientRect(),l=[...e.querySelectorAll('button,.row')].filter(b=>b.getClientRects().length).pop().getBoundingClientRect();return l.bottom<=m.top+2}"),"the end of the page is not under it")
    E("closeAll();void musicPage()"); W(500); ck(not see(),"its own page does without it"); q=lambda:pg.locator(".mrow .nm").all_inner_texts(); a=q(); mus(title="Goddess",i=1,path="/Музыка/06. Goddess (1).flac"); st["mus"]["i"]=1; W(300); b=q(); ck(a==b and not any(".flac" in t for t in a),"names in the queue stay: %s"%b); mus(title="Goddess (1)",artist="",read=False,i=1); W(80); ck("Музыка" not in pg.locator(".mttl").inner_text() and "Goddess (1)" in pg.locator(".mttl").inner_text(),"no folder in place of the artist while the tags are read"); mus(title="Goddess",artist="",read=True,i=1); W(80); ck("Музыка" in pg.locator(".mttl").inner_text(),"it stands there when there is no artist"); S("pl5"); E("closeAll()"); W(200)
    E("void openTerminal()"); W(500); ck(not see(),"nor does it lie on a terminal"); E("T.close();closeAll()"); pg.set_viewport_size({"width":1280,"height":800}); W(400); E("void pkgPage()"); W(500); ck(see(),"a wide screen: seen beside the page"); S("pl6"); E("closeAll()"); ev("music",None); W(150); pg.set_viewport_size({"width":360,"height":790})
    # ---- a service with a long trouble
    bad=[]; E("arrsOf=()=>[{id:'t',kind:'torr',name:'TorrServer',url:'http://10.0.0.2:8090'},{id:'r',kind:'radarr',name:'Radarr',url:'http://10.0.0.2:7878'}]") if False else None
    E("S.list.find(x=>x.id===S.cur).arr=[{id:'t',kind:'torr',name:'TorrServer',url:'http://10.0.0.2:8090'},{id:'r',kind:'radarr',name:'Radarr',url:'http://10.0.0.2:7878'}]")
    for sk in E("Object.keys(SKINS)"):
        E("k=>{mem.set('skin',k);theme();draw()}",sk)
        for w in(320,360,412,780):
            pg.set_viewport_size({"width":w,"height":790}); E("closeAll();void mediaPage()"); W(300); u(lambda:pg.locator(".spage .row.fault").count()==2,3000); W(60)
            r=E("(()=>{const l=[...document.querySelectorAll('.spage .row,.spage .btns')].filter(e=>e.getClientRects().length).map(e=>e.getBoundingClientRect()),o=[];l.forEach((a,i)=>{const b=l[i+1];if(b&&b.top<a.bottom-1)o.push('overlap '+i);if(a.width<innerWidth*.4&&innerWidth<700)o.push('narrow '+Math.round(a.width))});document.querySelectorAll('.spage .row *').forEach(e=>{const r=e.closest('.row').getBoundingClientRect(),q=e.getBoundingClientRect();if(q.height&&(q.bottom>r.bottom+1||q.right>r.right+1))o.push('out '+(e.className.baseVal??e.className))});return [...new Set(o)].slice(0,3)})()"); bad+=[f"{sk} {w}: {x}" for x in r]
            if w==360 and sk=="flow": S("pl7")
    ck(not bad,"a long trouble stays in its row %s"%bad[:5]); ck(E("mediaPage.toString().includes(\"add('fault')\")"),"and the row is marked so"); ck(not [e for e in errs if "404" not in e],f"no script errors {errs[:2]}")
main(go)
