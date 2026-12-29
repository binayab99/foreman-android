import re,json,glob,os
arb=json.load(open('st/catalog/en.arb',encoding='utf8'))
consts={}
for f in glob.glob('sw/web/src/**/*.ts*',recursive=True):
    s=open(f,encoding='utf8').read()
    for m in re.finditer(r'const (\w+)(?::[^=\n]+)? = "([^"]*)"',s): consts.setdefault(m[1],m[2])
    for m in re.finditer(r'const (\w+)(?::[^=\n]+)? = (\d[\d_*  ]*);',s):
        try: consts.setdefault(m[1],eval(m[2].replace('_','')))
        except: pass
def attrs(s,i):
    """parse attributes from i up to closing > ; returns dict, end"""
    a={}; n=len(s)
    while i<n:
        while i<n and s[i].isspace(): i+=1
        if s.startswith('/>',i): return a,i+2,True
        if s[i]=='>': return a,i+1,False
        if s.startswith('{',i): i=bal(s,i); continue
        m=re.match(r'[\w-]+',s[i:])
        if not m: return a,i+1,False
        k=m[0]; i+=len(k)
        if i<n and s[i]=='=':
            i+=1
            if s[i]=='"': j=s.index('"',i+1); a[k]=('s',s[i+1:j]); i=j+1
            else: j=bal(s,i); a[k]=('e',s[i+1:j-1].strip()); i=j
        else: a[k]=('e','true')
def bal(s,i):
    d=0;n=len(s);q=None
    while i<n:
        c=s[i]
        if q:
            if c=='\\': i+=1
            elif c==q: q=None
        elif c in '"`' : q=c
        elif c in "'" and not s[i-1].isalpha(): q=c
        elif s.startswith('/*',i): i=s.index('*/',i)+1
        elif s.startswith('//',i) and s[i-1]!=':': i=s.index('\n',i)
        elif c in '{([': d+=1
        elif c in '})]':
            d-=1
            if d==0: return i+1
        i+=1
    raise Exception
def key(e):
    e=e.strip()
    m=re.match(r'["\']([^"\']+)["\']$',e)
    if m: return m[1]
    return consts.get(e)
def txt(a):
    if not a: return None
    if a[0]=='s': return a[1]
    m=re.search(r't\(\s*"([^"]+)"',a[1])
    if m: return arb.get(m[1])
    m=re.match(r'"([^"]*)"$',a[1])
    if m: return m[1]
    if a[1] in consts: return consts[a[1]]
    return None
def options(e,s):
    if re.match(r'\w+$',e):
        m=re.search(r'const '+e+r'\b[^=]*=\s*',s)
        if not m: return None
        rest=s[m.end():m.end()+6000]
        k=rest.find('[')
        if k<0: return None
        e=rest[k:bal(rest,k)]
    o=[]
    for m in re.finditer(r'value:\s*("([^"]*)"|\w+),\s*label:\s*(t\(\s*"([^"]+)"|"([^"]*)")',e):
        v=m[2] if m[2] is not None else consts.get(m[1])
        l=arb.get(m[4]) if m[4] else m[5]
        if v is not None: o.append([v,l])
    return o or None
if __name__=='__main__':
    out=[];miss=[];seen={}
    for f in sorted(glob.glob('sw/web/src/pages/admin-settings/*.tsx')+glob.glob('sw/web/src/components/**/*.tsx',recursive=True)):
        if '.test' in f: continue
        s=open(f,encoding='utf8').read(); base=os.path.basename(f)[:-4]
        if 'form.' not in s and 'setValue' not in s: continue
        title=re.search(r'SettingsPageHeader[^>]*?title=\{t\("([^"]+)"',s)
        ev=[]
        for m in re.finditer(r'<(FieldGroup|AdvancedSection|SettingsSubheading|\w*Field|\w*FieldRow|Switch)\b(?=[\s/>])',s):
            try:a,e,sc=attrs(s,m.end())
            except Exception: continue
            ev.append((m.start(),m[1],a,e))
        for m in re.finditer(r'</(FieldGroup|AdvancedSection)>',s): ev.append((m.start(),'/'+m[1],{},0))
        ev.sort(key=lambda x:x[0])
        g=gd=sub=None;adv=False
        for p,n,a,e in ev:
            if n=='FieldGroup': g=txt(a.get('label'));gd=txt(a.get('description'));sub=None;continue
            if n=='/FieldGroup': g=gd=sub=None;continue
            if n=='AdvancedSection': adv=True;sub=None;continue
            if n=='/AdvancedSection': adv=False;sub=None;continue
            if n=='SettingsSubheading':
                m=re.search(r't\(\s*"([^"]+)"',s[e:e+300]); sub=arb.get(m[1]) if m else None; continue
            blob=' '.join(v[1] for v in a.values())
            ks=[key(k) for k in re.findall(r'(?:getValue|setValue|isDirty|envVar|restartKeys\.has)\(\s*([^,()]+?)\s*[,)]',blob)]
            ks=[k for k in dict.fromkeys(ks) if k]
            lab=txt(a.get('label'))
            if not ks or not lab:
                miss.append((base,n,ks,lab,blob[:110].replace('\n',' '))); continue
            r=dict(page=base,title=arb.get(title[1]) if title else None,comp=n,key=ks[0],label=lab,group=g,gdesc=gd,sub=sub,adv=adv,type=a.get('type',('s',''))[1],desc=txt(a.get('description')),hint=txt(a.get('hint')),unit=txt(a.get('unit')))
            if 'options' in a: r['options']=options(a['options'][1],s) or 'RAW '+a['options'][1][:80]
            if 'scale' in a: r['scale']=key(a['scale'][1]) if key(a['scale'][1]) else a['scale'][1]
            v=a.get('value',('',''))[1]
            m=re.search(r'\|\|\s*("[^"]*"|\w+)',v)
            if m: r['fallback']=key(m[1])
            extra=set(a)-set('label type description value onChange restartRequired managedByEnv dirty options unit hint scale id htmlFor'.split())
            if extra: r['extra']={k:a[k][1][:70] for k in extra}
            if len(ks)>1:r['also']=ks[1:]
            out.append(r)
    json.dump(out,open('cat.json','w',encoding='utf8'),indent=0,ensure_ascii=False)
    have={r['key'] for r in out}
    eff=set(open('keys_effective.txt',encoding='utf8').read().split())
    for r in out: print(r['page'][:18],'|',r['comp'],r['type'][:12],'|',r['key'],'|',r['label'],'|',r['group'],'|',r['sub'],'ADV' if r['adv'] else '',r.get('unit') or '',r.get('scale',''),(str(r['options'])[:90]) if 'options' in r else '',r.get('extra','') )
    print('MISSING'); [print(x) for x in miss]
    print('not in effective',have-eff); print('UNCOVERED',len(eff-have),' '.join(sorted(eff-have)))

