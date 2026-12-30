"""Page test of 8.35.4: many volumes and disks never push the NAS page aside, in every theme and on every screen."""
src=open('test/run_six.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg')+1],'run_six.py','exec'))
SIDE="""()=>{const l=document.querySelector('#list'),o=[];if(l.scrollWidth>l.clientWidth+1)o.push('page '+l.scrollWidth+'>'+l.clientWidth);
 l.querySelectorAll('.card2').forEach(c=>{const r=c.getBoundingClientRect();if(!r.width)return;c.querySelectorAll('*').forEach(e=>{if(e.closest('.segs,.strip,.favs,.cams,svg'))return;const q=e.getBoundingClientRect();if(q.width&&(q.right>r.right+1||q.left<r.left-1))o.push((e.className||e.tagName)+' in '+c.className)})});
 document.querySelectorAll('.icv>div').forEach(d=>{const b=d.querySelector('b');if(b.scrollWidth>b.clientWidth+1&&!/^.{12,}/.test(b.textContent))o.push('cut '+b.textContent)});const t=[...document.querySelectorAll('.tube')].map(e=>{const g=document.createRange();g.selectNodeContents(e.firstChild);return g.getBoundingClientRect()});t.forEach((a,i)=>{const b=t[i+1];if(b&&Math.abs(a.top-b.top)<2&&a.right>b.left)o.push('disks touch')});return [...new Set(o)].slice(0,4)}"""
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    login(pg); E=pg.evaluate; W(900); E("tab('nas')"); until(pg,lambda:E("!!(N.st&&N.st.volumes)"),6000)
    E("""window.vols=(n,d)=>{const s=N.st0=N.st0||N.st,o=[7,5,3,2,1,12,4,6,8,9,10,11].slice(0,n);if(n<7)o.sort((a,b)=>b-a);const V=o.map((k,i)=>({...s.volumes[0],id:'volume_'+k,vol_path:'/volume'+k,status:k===5?'degrade':'normal',size:{total:String((k%4+1)*3e12),used:String((k%4+1)*3e12*[.29,.77,.36,.86,.52,.97][i%6])}}));N.st=volSort({...s,volumes:V,disks:d?Array.from({length:d},(_,i)=>({...s.disks[0],id:'sata'+(i+1),name:'Drive '+(i+1)})):s.disks});draw()}""")
    for sk in E("Object.keys(SKINS)"):
        E("k=>{mem.set('skin',k);theme();draw()}",sk); bad=[]
        for w,h in ((320,700),(360,780),(412,892),(780,900),(915,412),(1280,800)):
            pg.set_viewport_size({"width":w,"height":h}); W(120)
            for n in (1,2,3,4,5,7,12):
                E("n=>vols(n,n>5?24:0)",n); W(40); r=E(SIDE); bad+=[f"{w} n{n}: {x}" for x in r]
                if n==7 and w in(360,412,1280): E("document.querySelector('.tubes,.icst,.store,.dnt,.dialb')?.scrollIntoView({block:'center'})"); pg.screenshot(path=f"/tmp/s/vo_{sk}_{w}.png")
        ck(not bad,f"{sk}: nothing sticks out {bad[:6]}")
    E("mem.set('skin','ice');theme();vols(7)"); W(100); ck(pg.locator(".icv b").all_inner_texts()==["Том 1","Том 2","Том 3","Том 4","Том 5","Том 7","Том 12"],"volumes in order: %s"%pg.locator(".icv b").all_inner_texts()); ck(not errs,f"no script errors {errs[:2]}")
main(go)
