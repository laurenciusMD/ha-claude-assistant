import sys,statistics as st
r=[tuple(map(int,z.split(','))) for z in open(sys.argv[1]) if z[:1].isdigit()]
def buendel(k,gap):
    g=[]
    for a,t,c,p in r:
        if c!=k: continue
        if g and t-g[-1][1]<gap: g[-1][1]=t;g[-1][2]=p;g[-1][3]+=1
        else: g.append([t,t,p,1])
    return g
def zu(k,gap=1500):
    out=[];pegel=1
    for a,b,p,n in buendel(k,gap):
        if p!=pegel:
            if p==0: s=a
            else: out.append((s/1e6,(a-s)/1e6))
            pegel=p
    return out
for gap in(500,1000,1500,3000): print('Lücke',gap,[len(zu(k,gap)) for k in(1,2)])
A,B=zu(1),zu(2)
print('Prellen max us',[max(b-a for a,b,_,_ in buendel(k,1500)) for k in(1,2)])
print('Schließdauer ms',[(round(min(d for _,d in x)*1e3,1),round(st.median(d for _,d in x)*1e3,1),round(max(d for _,d in x)*1e3,1)) for x in(A,B)])
# Reihenfolge beider Schalter
s=sorted([(t,'A') for t,_ in A]+[(t,'B') for t,_ in B])
print('Folge',''.join(x for _,x in s))
print('Phase B nach A',[round((min((b for b,_ in B if b>a),default=0)-a)/(n-a),2) for (a,_),(n,_) in zip(A,A[1:])])
print('Zeit | Periode ms | Hz')
for (a,_),(n,_) in zip(A,A[1:]): print(round(a-A[0][0],2),round((n-a)*1e3),round(1/(n-a),2),'#'*int(8/(n-a)/1))
