"""Page test of 8.36: the console of a container through DSM, SSH as the way round, the commands live in the terminal."""
src=open('test/run_new.py',encoding='utf-8').read(); exec(compile(src[:src.index('def go(pg')],'run_new.py','exec'))
real8=handle; IN={"bad":""}
def handle(page,m,a):
    if m in("ssh","inside","ttyIn","sshEnd","pin","shade"): st["calls"].append((m,a))
    if m=="inside":
        if IN["bad"]: raise Exception(IN["bad"])
        return None
    if m=="ssh": return {}
    if m in("ttyIn","sshEnd"): return None
    return real8(page,m,a)
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    login(pg); E=pg.evaluate; S=lambda n:pg.screenshot(path="/tmp/s/%s.png"%n); of=lambda *m:[c for c in st["calls"] if c[0] in m]; note=lambda:pg.locator(".tnote").inner_text(); pg.set_viewport_size({"width":360,"height":790}); E("mem.set('skin','flow');theme()"); h1=lambda:pg.locator(".tpage h1").inner_text(); quick=lambda:pg.locator(".tkeys.quick").inner_text()
    typ=lambda s:(pg.keyboard.type(s),pg.keyboard.press("Enter"),W(150))
    E("void contShell('radarr')"); W(1200); ck(of("inside")[-1][1]["name"]=="radarr" and of("inside")[-1][1]["cols"]>20 and not of("ssh"),"it opens through DSM, SSH is not touched"); ck(h1()=="radarr" and not pg.locator(".tmenu").is_visible() and pg.locator(".tpage .top [aria-label='Порт и вход']").count()==0 or not pg.locator(".tpage .top [aria-label='Порт и вход']").is_visible(),"the title says where one is, nothing of the NAS around"); ck("env" in quick() and "docker" not in quick(),"commands that make sense inside"); ev("tty","root@radarr:/# "); W(200); typ("ls"); ck("".join(c[1]["s"] for c in of("ttyIn"))=="ls\r","a command goes in"); S("cn1")
    ev("ttyEnd","net"); W(100); ck("прервалось" in note(),"a broken line is told"); E("heal&&heal(true)"); ck(until(pg,lambda:len(of("inside"))==2,6000) and h1()=="radarr" and not of("ssh"),"and it comes back into the same container, not to the NAS"); W(300)
    E("void openTerminal()"); W(700); ck(h1()=="Терминал" and len(of("ssh"))==1 and pg.locator(".tmenu").is_visible() and "env" not in quick().split("\n"),"who asks for the terminal of the NAS gets it, never the container"); ck(of("sshEnd"),"the console was closed first"); E("void contShell('sonarr')"); W(700); ck(h1()=="sonarr" and of("inside")[-1][1]["name"]=="sonarr","and the other way round"); typ("exit"); ev("ttyEnd",""); W(100); ck("Сеанс завершён" in note(),"exit"); E("T.close()"); W(200)
    E("void contShell('scratch')"); W(700); ev("tty","exec failed\r\n"); ev("ttyEnd",""); W(100); ck("ни bash, ни sh" in note(),"an image without a shell is named"); E("T.close()"); W(200)
    for code,w in (("inside:ws400","обратный прокси"),("inside:enter","права на Container Manager"),("inside:attach","Повторите"),("inside:ws302","ws302"),("timeout","DSM не открыл"),("othercert:nas.example name router.local","router.local")):
        IN["bad"]=code; E("void contShell('web')"); W(500); ck(w in note() and pg.locator(".tnote .btn").all_inner_texts()==["Через SSH","Повторить"],code+": "+note().split("\n")[0]); 
        if code.endswith("ws400"): S("cn2")
        E("T.close()"); W(150)
    IN["bad"]="inside:ws400"; E("void contShell('web')"); W(500); n=len(of("ssh")); pg.locator(".tnote .btn",has_text="Через SSH").click(); W(800); ck(len(of("ssh"))==n+1 and "docker exec -it web sh -c" in of("ttyIn")[-1][1]["s"] and h1()=="Терминал","the way round over SSH"); E("T.close()"); W(150); IN["bad"]=""
    k=len(st["calls"]); E("contShell('a;reboot')"); W(300); ck(not [1 for c in st["calls"][k:] if c[0] in("inside","ssh","ttyIn")],"a strange name goes nowhere")
    # the commands
    E("closeAll();tab('nas')"); W(500); t=pg.locator(".util").inner_text(); ck("Терминал" in t and "Команды" not in t,"no button of its own for the commands"); E("mem.set('bar',['files','cmds','photos'])"); ck(E("barKeys()")==["files","term","photos"],"who had it on the bar gets the terminal"); E("mem.set('bar',['cmds','term','files'])"); ck(E("barKeys()")==["term","files"],"once"); E("mem.set('grid',['cmds','term','past'])"); ck("cmds" not in E("gridKeys()"),"and the order of the page is not broken"); E("draw()"); W(200); E("localStorage.removeItem('bar');localStorage.removeItem('grid');draw()")
    E("cmdsSave([{id:'x1',n:'Место',c:'df -h',ask:true}]);void openTerminal()"); W(800); pg.locator(".tmenu").click(); W(200); pg.locator(".tpick").first.dispatch_event("contextmenu"); W(300); t=pg.locator(".sh").last.inner_text(); ck(all(x in t for x in("Ярлык на рабочий стол","В избранное","Плитка в шторке","Изменить","Удалить","Выполнить отдельно")),"all that its page could do is in the terminal"); S("cn3"); pg.locator(".sh .opt",has_text="В избранное").click(); W(200); ck(E("isFav({k:'cmd',p:'x1',n:'Место'})"),"a favourite from there"); ck(not errs,f"no script errors {errs[:2]}")
main(go)
