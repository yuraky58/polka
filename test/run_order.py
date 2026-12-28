"""Page tests of 8.22: the order of cameras."""
src=open('test/run_six.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg')+1],'run_six.py','exec'))
import mock_cam as K
M.cams_on(); real=handle; L=[dict(id=i,name=n,st=s,model="") for i,n,s in((11,"Кухня",1),(12,"Верёвка",1),(13,"Двор",1),(14,"Домофон",7),(15,"Телефон",1),(16,"Гараж",1))]; DEAD={12,15}; ASK=[]
def handle(page,m,a):
    if m=="cams": return dict(list=[dict(c) for c in L],mute=[],blind=False)
    if m=="camCan": return dict(move=False,zoom=False,spots=[])
    if m=="camLive": return dict(how="stream",rate=1,bad="",sound=dict(st="off",why=""),why="",film="",fps=15,w=0,h=0,codec="",make=0,send=0,speed=0,age=80,gap=90)
    if m=="camRecs": return dict(total=0,list=[])
    if m in("sceneAt","sceneOpen","sceneOff"): return None
    return real(page,m,a)
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    def cam(r):
        q=dict(U.parse_qsl(U.urlsplit(r.request.url).query)); i=int(q["id"]); ASK.append((i,q.get("s")))
        r.fulfill(status=404) if i in DEAD else r.fulfill(body=K.pic(i%3+1,1,320),content_type="image/jpeg")
    for p in("cam","live"): pg.context.route("https://polka.local/%s?**"%p,cam)
    u=lambda f,ms=5000: until(pg,f,ms); E=pg.evaluate; sh=lambda:pg.locator(".sh").last; top=lambda:pg.locator(".spage").last
    names=lambda:pg.locator(".cam_ .nm").all_inner_texts(); rows=lambda:[x.split("\n")[0] for x in sh().locator(".cor>span").all_inner_texts()]
    login(pg); W(900); E("camsPage()"); u(lambda:len(names())==6)
    ck(names()==["Кухня","Верёвка","Двор","Телефон","Гараж","Домофон"],"one that is switched off is the last by itself: %s"%names()); ck(u(lambda:sorted(E("mem.get(camMem('camnopic'),[])"))==[12,15],12000),"those without a picture are remembered"); ck(names()[1]=="Верёвка","nothing jumps while one looks")
    pg.locator('.spage .top [aria-label="Обновить"]').last.click(); W(300); ck(u(lambda:names()==["Кухня","Двор","Гараж","Верёвка","Домофон","Телефон"]),"next time they are below: %s"%names()); shot("ord_page")
    E("window.t0=[...document.querySelectorAll('.cam_')];1"); u(lambda:pg.locator(".cam_ img").count()==3)
    pg.locator(".opt",has_text="Порядок камер").click(); u(lambda:len(rows())==6); W(300); ck(rows()==names(),"the list has the same order"); shot("ord_sheet"); ck("нет картинки" in sh().inner_text() and "выключена" in sh().inner_text(),"and says why one is below")
    def drag(n,to,up=True):
        a=sh().locator(".cor",has_text=n).locator(".grab").bounding_box(); b=sh().locator(".cor",has_text=to).locator(".grab").bounding_box(); x=a["x"]+a["width"]/2; pg.mouse.move(x,a["y"]+a["height"]/2); pg.mouse.down(); pg.mouse.move(x,(a["y"]+b["y"])/2+26,steps=6); pg.mouse.move(x,b["y"]+b["height"]/2,steps=6)
        if up: pg.mouse.up(); W(200)
    drag("Гараж","Кухня",False); shot("ord_drag"); pg.mouse.up(); W(200); ck(rows()[:3]==["Гараж","Кухня","Двор"],"dragged to the top: %s"%rows()); ck(names()==rows(),"the tiles follow at once"); ck(E("t0.every(e=>e.isConnected)") and pg.locator(".cam_ img").count()==3,"the same tiles: no picture is lost"); ck(sh().locator(".tg").is_checked(),"those that do not work stay below")
    drag("Гараж","Двор"); ck(rows()[:3]==["Кухня","Двор","Гараж"],"and down again: %s"%rows()); g=sh().locator(".cor",has_text="Гараж").locator(".grab"); g.focus(); pg.keyboard.press("ArrowUp"); W(100); ck(rows()[:3]==["Кухня","Гараж","Двор"] and "место 2 из 6" in E("document.activeElement.getAttribute('aria-label')"),"by the keys too")
    ck(E("mem.get(camMem('camord'))")==[11,12,16,14,15,13],"a camera that does not work keeps its place for later: %s"%E("mem.get(camMem('camord'))"))
    n=sh().locator(".cor",has_text="Кухня").first.locator(".grab").bounding_box(); before=rows(); pg.mouse.move(n["x"]+20,n["y"]+20); pg.mouse.down(); pg.mouse.move(n["x"]+20,n["y"]+150,steps=5); E("document.querySelector('.cor.held .grab').dispatchEvent(new PointerEvent('pointercancel',{bubbles:true}))"); pg.mouse.up(); W(150); ck(rows()==before and pg.locator(".cor.held").count()==0,"broken off: nothing changes")
    drag("Верёвка","Кухня"); ck(rows()[0]=="Верёвка" and not sh().locator(".tg").is_checked() and names()==rows(),"one that does not work put on top by hand: own order from now on, %s"%rows()); sh().locator(".tg").click(); W(200); ck(rows()[:3]==["Кухня","Гараж","Двор"] and names()==rows(),"the switch puts them below again: %s"%rows())
    B("Готово").click(); W(300); DEAD.discard(12); ck(u(lambda:12 not in E("mem.get(camMem('camnopic'),[])"),12000),"a picture has come: it works"); pg.locator('.spage .top [aria-label="Обновить"]').last.click(); W(300); ck(u(lambda:names()[0]=="Верёвка" and len(names())==6),"and is back in its place: %s"%names())
    for c in L[1:]: DEAD.add(c["id"])
    DEAD.add(11); k=E("JSON.stringify(mem.get(camMem('camnopic'),[]))"); pg.locator('.spage .top [aria-label="Обновить"]').last.click(); W(10000); ck(E("JSON.stringify(mem.get(camMem('camnopic'),[]))")==k,"no connection at all: no camera is blamed"); DEAD.clear()
    L.pop(); L.append(dict(id=17,name="Новая",st=1,model="")); pg.locator('.spage .top [aria-label="Обновить"]').last.click(); W(500); ck(u(lambda:len(names())==6) and "Новая" in names() and "Гараж" not in names(),"another set of cameras: %s"%names()); L.pop(); pg.locator('.spage .top [aria-label="Обновить"]').last.click(); W(300); ck(u(lambda:len(names())==5) and pg.locator(".cams.odd").count()==1,"five of them"); ASK.clear(); ck(u(lambda:any(s=="mid" for _,s in ASK),9000) and len({i for i,s in ASK if s=="mid"})==1,"the wide one has the larger picture")
    for k in("flow","ice","home","panel","dusk"): E(f"mem.set('skin','{k}');theme()"); pg.locator(".opt",has_text="Порядок камер").click(); W(350); shot("ord_"+k); B("Готово").click(); W(250)
    pg.locator(".cam_").first.click(); ck(u(lambda:pg.locator(".cface canvas").count()==1),"a tile opens its camera"); E("closeAll();tab('nas')"); W(300); E("draw()"); ck(pg.locator(".camc").count()==1,"the card is there"); bad=[e for e in errs if "404" not in e]; ck(bad==[],f"no script errors {bad[:2]}")
main(go)
