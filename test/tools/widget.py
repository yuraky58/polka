"""Draws the widget layouts as HTML, to look at every size without a phone. It reads the real XML and colours; fonts and corners of a phone may differ a little."""
import re, sys, xml.etree.ElementTree as X
A='{http://schemas.android.com/apk/res/android}'; R=__file__.rsplit('/test/',1)[0]+'/res/'
def colors(night): return {c.get('name'):'#'+c.text[-6:] for c in X.parse(R+('values-night' if night else 'values')+'/widget.xml').getroot()}
def svg(n,c):
    s=open(R+'drawable/%s.xml'%n).read(); return ''.join('<path d="%s" fill="none" stroke="%s" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>'%(d,c[k]) for d,k in re.findall(r'pathData="([^"]+)" android:strokeColor="@color/(\w+)"',s))
WORDS={x.get('name'):x.text for x in X.parse(R+'values-ru/s.xml').getroot()}
def word(t): return WORDS[t[8:]] if t.startswith('@string/') else t
def px(v): return v.replace('dp','px').replace('sp','px')
def node(e,d,c,par,extra=None):
    g=lambda k,z='':e.get(A+k,z); id=g('id').split('/')[-1]; v=dict(d.get(id,{})); vis=v.get('vis',g('visibility')!='gone')
    if not vis: return ''
    horiz=par=='h'; st=['box-sizing:border-box']; w,h,wt=g('layout_width'),g('layout_height'),g('layout_weight')
    st.append('width:'+('100%' if w=='match_parent' and not horiz else 'auto' if w in('wrap_content','match_parent') else px(w))); st.append('height:'+('100%' if h=='match_parent' else 'auto' if h=='wrap_content' else px(h)))
    st.append('flex:%s'%('%s %s 0'%(wt,wt) if wt else '0 0 auto')); st.append('min-width:0;min-height:0')
    for a,b in(('marginTop','margin-top'),('marginLeft','margin-left'),('marginRight','margin-right'),('marginBottom','margin-bottom')):
        if g('layout_'+a): st.append(b+':'+px(g('layout_'+a)))
    if g('layout_marginLeft').startswith('-'): st.append('width:calc(100% + 6px)')
    for a,b in(('padding','padding'),('paddingLeft','padding-left'),('paddingRight','padding-right'),('paddingTop','padding-top'),('paddingBottom','padding-bottom')):
        if g(a): st.append(b+':'+px(g(a)))
    bg=g('background').split('/')[-1]
    if bg: st.append('background:%s;border-radius:%s'%(c['w_ground' if bg=='w_bg' else 'w_tile'],dict(w_bg='24px',w_tile='14px',w_round='22px')[bg]))
    if e.tag=='TextView': 
        t=v.get('text',word(g('text'))); two=g('maxLines')=='2'; return '<div style="%s;color:%s;font-size:%s;font-weight:%s;line-height:1.2;overflow:hidden;%s;%s">%s</div>'%(';'.join(st),c[g('textColor').split('/')[-1]],px(str(v.get('size',g('textSize')))),700 if g('textStyle') else 400,'display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical' if two else 'white-space:nowrap;text-overflow:ellipsis','text-align:right' if g('gravity')=='right' else '',t)
    if e.tag=='ImageView': return '<svg viewBox="0 0 24 24" style="%s">%s</svg>'%(';'.join(st),svg(g('src').split('/')[-1],c))
    if e.tag=='ProgressBar':
        p=v.get('p',int(g('progress'))); n=g('progressDrawable').split('/')[-1]; col='#E5484D' if n.endswith('2') else '#2F6BFF'
        if 'ring' in n: return '<svg viewBox="0 0 100 100" style="%s;position:absolute;inset:0"><circle cx=50 cy=50 r=44.2 fill=none stroke="%s" stroke-width=10 /><circle cx=50 cy=50 r=44.2 fill=none stroke="%s" stroke-width=10 pathLength=100 stroke-dasharray="%d 100" transform="rotate(-90 50 50)"/></svg>'%(';'.join(st),c['w_track'],col,p)
        return '<div style="%s;background:%s;border-radius:4px;overflow:hidden"><div style="width:%d%%;height:100%%;background:%s;border-radius:4px"></div></div>'%(';'.join(st),c['w_track'],p,col)
    o='h' if e.tag=='LinearLayout' and g('orientation')=='horizontal' else 'v'; gv=g('gravity')
    if e.tag=='FrameLayout': o='v'; st.append('display:flex;flex-direction:column;position:relative;align-items:center;justify-content:center')
    else: st.append('display:flex;flex-direction:%s'%('row' if o=='h' else 'column')+(';align-items:center;justify-content:center' if gv=='center' else ';align-items:center' if gv=='center_vertical' else ''))
    kids=v.get('kids'); inner=''.join(tree(n,x,c,o) for n,x in kids) if kids else ''.join(node(k,d,c,o) for k in e); return '<div style="%s">%s</div>'%(';'.join(st),inner)
def tree(name,d,c,par='v'): return node(X.parse(R+'layout/%s.xml'%name).getroot(),d,c,par)
