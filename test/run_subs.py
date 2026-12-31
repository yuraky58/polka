"""Page test of 8.38.4: from what the settings open one comes back to them; round buttons do not touch."""
src=open('test/run_six.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg')+1],'run_six.py','exec'))
real=handle
def handle(page,m,a):
    if m=="players": return [dict(p="org.videolan.vlc",n="VLC"),dict(p="x.y",n="Другой")]
    return real(page,m,a)
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    E=pg.evaluate; u=lambda f,ms=5000:until(pg,f,ms); login(pg); W(500); sh=lambda:pg.locator(".shade:not(.bye) .sh"); h=lambda:sh().locator("h2").all_inner_texts(); E("window.sy=()=>document.querySelector('.shade:not(.bye) .shb').scrollTop;1")
    names=E("(()=>{settings();const l=[...document.querySelectorAll('.sh .opt')].map(e=>e.querySelector('span').firstChild.textContent);closeAll();return l})()"); W(400); skip=("Выйти","Убрать NAS из списка"); ck(len(names)>15,"what there is: %s"%names); bad=[]
    for n in names:
        if n in skip: continue
        E("settings()"); W(120); o=sh().locator(".opt").nth(names.index(n)); o.scroll_into_view_if_needed(); o.click(); y=E("subFrom?subFrom.y:-1"); ok=u(lambda:E("layers.length")==1 and h()!=["Настройки"] and (sh().count()>0 or pg.locator(".spage").count()>0)); W(350); E("layers[layers.length-1].close(true)"); ok=ok and u(lambda:h()==["Настройки"],2500); W(60)
        z=E("sy()")
        if not ok or y<0 or abs(z-y)>3: bad.append((n,h(),E("layers.length"),ok,y,z))
        E("closeAll()"); W(260)
        if sh().count() or E("layers.length"): bad.append((n,"stays after all is closed"))
    ck(not bad,"each leads back to the same line: %s"%bad)
    # a choice made is a way back as well, and is seen there
    E("settings()"); W(150); sh().locator(".opt",has_text="Чем открывать видео").click(); u(lambda:"Другой" in sh().last.inner_text()); shot("sub1"); sh().locator(".opt",has_text="Другой").click(); ck(u(lambda:h()==["Настройки"]) and "Другой" in sh().locator(".opt",has_text="Чем открывать видео").inner_text(),"chosen and shown"); shot("sub2"); E("layers[0].close()"); W(400); ck(E("layers.length")==0,"closed for good")
    # going elsewhere is not a way back
    E("settings()"); W(150); sh().locator(".opt",has_text="Настройки DSM").click(); W(600); pg.locator("[data-t=files]").last.click(); W(600); ck(E("layers.length")==0 and E("S.tab")=="files","another section: no settings over it"); E("settings()"); W(150); E("layers[0].close()"); W(400); ck(E("layers.length")==0,"closed by itself: stays closed")
    E("settings()"); W(150); sh().locator(".opt",has_text="Настройки DSM").click(); W(500); pg.locator(".spage .opt",has_text="Пользователи").first.click(); W(500); back(); W(400); ck(pg.locator(".spage").count()==1 and sh().count()==0,"two steps down, one back"); back(); ck(u(lambda:h()==["Настройки"]),"and one more"); E("closeAll()"); W(300)
    for k in ("flow","ice","home","night"):
        E("k=>{mem.set('skin',k);theme();void noticesPage()}",k); W(900); E("(()=>{const t=document.querySelector('.spage .top');if(!t.querySelector('[data-t=own]')){const g=t.querySelector('[data-t=set]').cloneNode(true);t.querySelector('h1').after(g)}})()"); g=E("(()=>{const b=[...document.querySelectorAll('.spage .top .ib')].slice(1).map(e=>e.getBoundingClientRect()).filter(r=>r.width);return b.slice(1).map((r,i)=>Math.round(r.left-b[i].right))})()"); ck(k=="night" or g and min(g)>=8,"%s: air between the buttons, %s"%(k,g)); shot("gap_"+k); E("closeAll()"); W(200)
    ck(not errs,"no script errors %s"%errs[:3])
main(go)
