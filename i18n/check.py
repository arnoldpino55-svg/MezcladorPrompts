import json,sys
n=sys.argv[1]
en=json.load(open(f'/workspace/promptsvideo/i18n/en_part{n}.json'))
es=json.load(open(f'/workspace/promptsvideo/i18n/es_part{n}.json'))
ok=True
for k,v in en.items():
    if k not in es: print('MISSING',k); ok=False; continue
    e=es[k]
    for f,g in (('text','textEs'),('neg','negEs')):
        a=v[f].split('\n'); b=e.get(g,'').split('\n') if v[f] else ['']
        if v[f] and len(a)!=len(b): print('LINECOUNT',k,f,len(a),len(b)); ok=False
        if v[f]:
            for i,(x,y) in enumerate(zip(a,b)):
                if (x.strip()=='')!=(y.strip()==''): print('BLANK MISMATCH',k,f,i); ok=False
                for tok in ['#FFFFFF','2304x1728','1080x1920','3840x2160','2160x3840','85mm','50mm']:
                    if tok in x and tok not in y: print('TOKEN',tok,k,f,i); ok=False
        if not v[f] and e.get(g,''): print('EXTRA',k,g); ok=False
    if k=='claude_reutilizable' and '[PEGA UN BLOQUE DE ABAJO]' not in e['textEs']: print('PLACEHOLDER'); ok=False
print('OK' if ok else 'FAIL')
