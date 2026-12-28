"""Page test of 8.27: the bar is put together by the person."""
src=open('test/run_six.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg')+1],'run_six.py','exec'))
EN=open('assets/lang/en.json',encoding='utf-8').read().strip()
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    E=pg.evaluate; u=lambda f,ms=3000:until(pg,f,ms); sh=lambda:pg.locator(".sh").last; bar=lambda:E("[...document.querySelectorAll('.tabs [data-t]')].map(b=>b.dataset.t)"); rows=lambda:sh().locator(".cor>span").evaluate_all("l=>l.map(e=>e.firstChild.data)")
    login(pg); W(700); base=["nas","files","photos","notes","transfers"]; ck(bar()==base and pg.locator("[data-off]").count()==0,"nobody changed it: as before")
    E("mem.set('notes',false);mem.set('slot','cams');draw()"); ck(bar()==["nas","files","photos","cams","transfers"] and pg.locator("[data-off=notes]").count()==1,"what was chosen in an earlier version stays"); E("mem.set('notes',true);mem.set('slot','');draw()")
    z=pg.locator(".tabs [data-t=files]").bounding_box(); pg.mouse.move(z["x"]+20,z["y"]+20); pg.mouse.down(); W(650); ck(pg.locator(".sh .barl").count()==1,"a long press opens the settings"); pg.mouse.up(); W(200); ck(pg.locator(".sh .barl").count()==1 and E("S.tab")=="nas","lifting the finger neither closes them nor changes the tab"); shot("bar1")
    ck(rows()==["Файлы","Фото","Заметки","Передачи"],"the places: %s"%rows()); ck(not sh().get_by_role("button",name="Как было").is_visible(),"nothing to put back yet"); add=lambda t:sh().locator(".opt",has_text=t).first.click()
    add("Контейнеры"); W(100); ck(sh().locator(".cor").nth(4).locator(".far").is_visible() and not sh().locator(".cor").nth(3).locator(".far").is_visible(),"the fifth waits for a wide screen"); ck(bar()==base,"a phone shows five")
    def drag(n,to):
        a=sh().locator(".cor",has_text=n).locator(".grab"); b=sh().locator(".cor",has_text=to).locator(".grab"); a.scroll_into_view_if_needed(); a=a.bounding_box(); b=b.bounding_box(); x=a["x"]+20; pg.mouse.move(x,a["y"]+26); pg.mouse.down(); pg.mouse.move(x,(a["y"]+b["y"])/2+26,steps=6); pg.mouse.move(x,b["y"]+26,steps=6); pg.mouse.up(); W(200)
    drag("Контейнеры","Файлы"); ck(bar()==["nas","conts","files","photos","notes"],"dragged to the top: %s"%bar()); ck(E("counted()")=="nas" and pg.locator("[data-off=transfers]").count()==1,"transfers are now among the buttons of the NAS tab")
    ev("transfers",dict(list=[],active=3,held=0,total=3)); W(150); ck(pg.locator("[data-t=nas] em").inner_text()=="3","their number is on NAS"); ev("transfers",dict(list=[],active=0,held=0,total=0)); W(150); ck(pg.locator(".tabs em").count()==0,"and goes away")
    sh().get_by_label("Убрать: Фото").click(); W(100); ck(bar()==["nas","conts","files","notes","transfers"],"taken away: %s"%bar())
    for t in("Планировщик задач","Журнал DSM","Камеры","Терминал","Общие папки"): add(t); W(60)
    ck(len(rows())==9,"nine at most: %s"%rows()); add("Центр пакетов"); W(100); ck(len(rows())==9 and "Больше 9" in pg.locator("#toast").inner_text(),"the tenth is refused"); shot("bar2"); B("Готово").last.click(); W(300)
    pg.locator("[data-off=photos]").click(); W(300); ck(E("S.tab")=="photos" and pg.locator(".tabs .on").count()==0,"a tab off the bar opens from NAS"); shot("bar_off"); pg.locator(".tabs [data-t=nas]").click(); W(200); pg.locator(".tabs [data-t=conts]").click(); W(400); ck(pg.locator(".spage h1").last.inner_text()=="Контейнеры","a page opens over the tab"); back()
    pg.set_viewport_size({"width":1100,"height":800}); W(500); ck(len(bar())==10 and pg.locator(".rail .cog").is_visible(),"a tablet shows all: %s"%bar()); shot("bar_wide"); pg.locator(".rail [data-t=tasks]").click(); W(400); pg.locator(".rail [data-t=log]").click(); W(400); ck(pg.locator(".spage").count()==1,"on a wide screen one shortcut replaces the other"); E("closeAll()")
    pg.set_viewport_size({"width":850,"height":390}); W(400); shot("bar_low"); ck(E("(()=>{const r=document.querySelector('.rail');return r.scrollHeight>r.clientHeight?getComputedStyle(r).overflowY:'auto'})()")=="auto","a phone on its side can scroll it"); pg.set_viewport_size({"width":360,"height":792}); W(400)
    E("mem.set('tab','photos');S.tab='nas';draw();barSheet()"); W(200); sh().get_by_role("button",name="Как было").click(); W(150); ck(bar()==base and E("mem.get('bar',null)") is None,"back as it was"); E("closeAll()")
    E("mem.set('bar',['zzz','files','files','nas']);draw()"); ck(bar()==["nas","files"],"nonsense is left out: %s"%bar()); E("mem.set('bar',[]);draw()"); ck(bar()==["nas"] and pg.locator("[data-off]").count()==4,"NAS alone, everything can be reached"); shot("bar_one")
    was=E("N.err"); E("N.err='net';draw()"); ck(pg.locator("[data-off]").count()==4,"also when the NAS does not answer"); E("N.err='';N.user=true;draw()"); ck(pg.locator("[data-off]").count()==4,"and without administrator rights"); E("N.user=false;draw()")
    def fits(w):
        bad=[]
        for sk in E("Object.keys(SKINS)"):
            for i in range(0,20,4): bad+=E("""([k,i])=>{mem.set('skin',k);theme();mem.set('bar',Object.keys(SLOT).slice(i,i+4));draw();return [...document.querySelectorAll('.caps button')].filter(b=>b.scrollWidth>b.clientWidth+1).map(b=>k+' '+b.dataset.t+' '+b.scrollWidth+'>'+b.clientWidth)}""",[sk,i])
        ck(not bad,"every name fits at 360, %s: %s"%(w,bad))
    fits("Russian"); pg.context.route("https://polka.local/dict.js",lambda r:r.fulfill(body="const LANG = 'en', DICT = "+EN+";",content_type="text/javascript")); pg.goto("https://polka.local/index.html"); W(700); pg.locator(".tabs").count() or E("native('login',{url:'https://192.168.1.10:5001',user:'yura',pass:'p&ss=ё',otp:'',remember:true,pin:'x'}).then(s=>{setState(s);enter()})"); pg.locator(".tabs").wait_for(); fits("English"); ck(not errs,"no script errors %s"%errs[:2])
main(go)
