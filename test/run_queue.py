"""Page tests of 7.3: pause, speed, virtual machines, VLC, version of an old Arc."""
src=open('test/run_new.py',encoding='utf-8').read(); exec(compile(src[:src.index('def go(pg')],'run_new.py','exec'))
real9=handle; PICK=[]; LIM={"kb":0,"away":True}; st["vlc"]=True
def handle(page,m,a):
    if m in("pause","resume"): st["calls"].append((m,a)); return None
    if m=="pick": PICK.append(a["kind"]); return None
    if m=="limit": LIM.update(a); return LIM
    return real9(page,m,a)
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    login(pg); E=pg.evaluate; txt=lambda s:pg.locator(s).first.inner_text(); last=lambda:[c for c in st["calls"] if c[0] in("pause","resume","cancel","play")][-1]
    tr=[dict(id=1,kind="up",name="Отпуск.mkv",path="/Видео",size=4e9,done=1e9,state="run",error=""),dict(id=2,kind="up",name="b.jpg",path="/photo",size=5e6,done=0,state="wait",error=""),dict(id=3,kind="down",name="c.zip",path="/x",size=1e9,done=4e8,state="hold",error=""),dict(id=4,kind="down",name="d.txt",path="/x",size=9,done=9,state="ok",error="")]
    E("tab('transfers')"); ev("transfers",dict(list=tr,active=2,held=1,total=4)); until(pg,lambda:pg.locator("#list .row").count()==4,2000); shot("q1"); row=lambda n:pg.locator("#list .row",has_text=n)
    ck("Пауза, 381 МБ из 954 МБ" in row("c.zip").inner_text() and row("c.zip").locator(".bar").count()==1,"a paused one says how much is there"); ck([x.split(".")[0] for x in pg.locator("#list .nm").all_inner_texts()][:3]==["Отпуск","b","c"],"order: running, waiting, paused")
    pg.get_by_label("Приостановить: Отпуск.mkv").click(); ck(last()==("pause",{"id":1}),"pause one"); pg.get_by_label("Продолжить: c.zip").click(); ck(last()==("resume",{"id":3}),"go on with one"); pg.get_by_label("Приостановить все").click(); ck(last()==("pause",{"id":-1}),"pause all"); ck(pg.get_by_label("Убрать завершённые").count()==0,"nothing to clear while there is work")
    for t in tr[:2]: t["state"]="hold"
    ev("transfers",dict(list=tr,active=0,held=3,total=4)); pg.get_by_label("Продолжить все").wait_for(); ck(pg.locator("[data-t=transfers] em").count()==0,"no counter on the bar when all is paused"); pg.get_by_label("Продолжить все").click(); ck(last()==("resume",{"id":-1}),"go on with all"); pg.get_by_label("Отменить все").click(); ck("Осталось: 3 файла" in txt(".sh"),"cancelling counts the paused too"); back()
    ck("без ограничения" in txt("#list .chip"),"speed is on the page"); pg.locator("#list .chip").click(); pg.locator(".sh .opt").nth(4).click(); until(pg,lambda:LIM["kb"]==5120,1500); ck(LIM=={"kb":5120,"away":True},"limit is set"); shot("q2"); pg.locator(".sh input").click(); until(pg,lambda:not LIM["away"],1500); ck(LIM["away"] is False,"at home too"); back(); ck("Не быстрее 5 МБ/с" in txt("#list .chip"),"and shown: "+txt("#list .chip"))
    # files that Android has closed again
    g=[dict(id=10+i,kind="up",name="%02d. Песня.flac"%i,path="/music",size=3e7,done=1e6 if i==1 else 0,state="err",error="gone") for i in range(1,11)]+[dict(id=30,kind="down",name="e.zip",path="/x",size=9,done=0,state="err",error="gone")]
    ev("transfers",dict(list=g,active=0,held=0,total=11)); until(pg,lambda:pg.locator("#list .warn").count()==1,2000); ck("10 файлов ждут вас" in txt("#list .warn"),"one place for all lost files: "+txt("#list .warn").replace("\n"," ")); shot("q_gone"); ck("Нет доступа" in row("01. Песня").inner_text() and "Нет доступа" not in row("e.zip").inner_text(),"each says it briefly")
    n=len(PICK); pg.locator("#list .warn .btn").click(); pg.get_by_label("Повторить: 03. Песня.flac").click(); ck(until(pg,lambda:PICK[n:]==["again","again"],1500) or PICK[n:]==["again","again"],"both ways ask for the files: %s"%PICK[n:]); ev("again",dict(n=8,of=10)); ck("Продолжаем: 8 файлов. Остальные не подошли" in txt("#toast"),"says what came of it"); ev("again",dict(n=0,of=1)); ck("другие файлы" in txt("#toast"),"other files are not taken")
    ev("transfers",dict(list=g[:1],active=0,held=0,total=1)); W(200); ck("1 файл ждёт вас" in txt("#list .warn"),"one file"); ev("transfers",dict(list=[],active=0,held=0,total=0)); W(200); ck(pg.locator("#list .warn").count()==0,"nothing lost, nothing said")
    # virtual machines
    E("vmPage()"); pg.locator(".spage .row",has_text="Debian").wait_for(); ck("Работает, 192.168.1.77, ядер: 4, память 8,0 ГБ" in txt(".spage .row >> nth=1"),"machines: "+txt(".spage .row >> nth=1").replace("\n"," ")); shot("q3")
    pg.locator(".spage .row",has_text="Debian").click(); pg.locator(".sh .opt",has_text="Запустить").click(); until(pg,lambda:M.ACTS[-1:]==[("poweron","g2")],2000); ck(M.ACTS[-1]==("poweron","g2"),"machine started")
    pg.locator(".spage .row",has_text="Windows").click(); pg.locator(".sh .opt",has_text="Обесточить").click(); until(pg,lambda:"вилку" in pg.locator(".sh").last.inner_text(),1500); ck("вилку" in pg.locator(".sh").last.inner_text() and M.ACTS[-1]==("poweron","g2"),"cutting the power asks first"); pg.locator(".sh .btn.del").click(); until(pg,lambda:M.ACTS[-1]==("poweroff","g1"),2000); ck(M.ACTS[-1]==("poweroff","g1"),"power is cut"); back()
    seg=lambda:pg.locator(".spage .seg button").all_inner_texts(); on=lambda:pg.locator(".spage .seg .on").inner_text(); h1=lambda:pg.locator(".spage h1").last.inner_text()
    E("dockPage('c')"); pg.locator(".spage .pair").first.wait_for(); until(pg,lambda:len(seg())==2,2000); ck(seg()==["Контейнеры","Машины"] and on()=="Контейнеры" and h1()=="Контейнеры","containers and machines: a switch at the top"); ck(pg.locator(".spage .row",has_text="Virtual Machine Manager").count()==0,"nothing to scroll to below"); shot("q4")
    pg.locator(".spage .seg button",has_text="Машины").click(); pg.locator(".spage .row",has_text="Debian").wait_for(); ck(on()=="Машины" and h1()=="Виртуальные машины" and pg.locator(".spage .pair").count()==0,"the other side"); shot("q5"); back(); E("dockPage()"); pg.locator(".spage .row",has_text="Debian").wait_for(); ck(on()=="Машины","the last side is kept"); back()
    E("dockPage('c')"); pg.locator(".spage .pair").first.wait_for(); ck(on()=="Контейнеры","who asks for containers gets them"); back()
    M.VMON[0]=False; E("dockPage()"); pg.locator(".spage .pair").first.wait_for(); ck(h1()=="Контейнеры" and seg()==[],"machines are gone from the NAS: containers, no switch"); back(); M.VMON[0]=True
    M.VMON[0]=False; E("vmPage()"); T("не установлен").wait_for(); ck(True,"no such package"); back(); M.VMON[0]=True
    # VLC
    E("play({path:'/Видео/a.mkv',name:'a.mkv'})"); until(pg,lambda:last()[0]=="play",1500); ck(last()[1]["vlc"] is True,"video goes to VLC"); E("settings()"); pg.locator(".sh .sw",has_text="Видео сразу в VLC").locator("input").click(); back(); E("play({path:'/Видео/a.mkv',name:'a.mkv'})"); until(pg,lambda:last()[1].get("vlc") is False,1500); ck(last()[1]["vlc"] is False,"or stays in Polka")
    ck(E("arcRead('HAS=arc\\nLVERSION=1.5.10\\nHAS=redpill').v")=="1.5.10","version of an old Arc is read")
    for w,hh in((320,640),(360,792),(792,360),(860,945)): pg.set_viewport_size(dict(width=w,height=hh)); E("tab('transfers')"); W(120); r=E("[...document.querySelectorAll('.top *,#list *')].filter(e=>e.getBoundingClientRect().right>innerWidth+1&&!e.closest('svg,.chips')).length"); ck(r==0,f"fits {w}"); shot(f"q5_{w}")
    ck(not errs,f"no script errors {errs[:3]}")
main(go)
