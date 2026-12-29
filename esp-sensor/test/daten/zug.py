import sys,io,contextlib,statistics as st
sys.argv=[sys.argv[0],sys.argv[1]]
with contextlib.redirect_stdout(io.StringIO()): exec(open(__file__.replace('zug.py','aus.py')).read())
# je Schalter Mitte zwischen den Doppelimpulsen = Magnet genau davor
ev=[]
for t,x in s:
    if ev and ev[-1][1]==x and ev[-1][2]==1: ev[-1]=[(ev[-1][0]+t)/2,x,2,t-ev[-1][0]]
    else: ev.append([t,x,1,0])
t0=ev[0][0]
print('Einzelne',sum(e[2]==1 for e in ev),'Paare',sum(e[2]==2 for e in ev))
# Umdrehung: benachbartes Paar a,b mit kleiner Lücke; Richtung aus Reihenfolge
i=0;um=[]
while i<len(ev)-1:
    p,q=ev[i],ev[i+1]
    nxt=ev[i+2][0]-q[0] if i+2<len(ev) else 9
    if p[1]!=q[1] and q[0]-p[0]<nxt: um.append(((p[0]+q[0])/2-t0,'>' if p[1]=='A' else '<',(q[0]-p[0])*1e3));i+=2
    else: um.append((p[0]-t0,'?'+p[1],0));i+=1
z=[]
for u in um:
    if z and z[-1][0]==u[1][0] : z[-1][1].append(u)
    else: z.append([u[1][0],[u]])
for d,l in z: print(d,len(l),'von',round(l[0][0],2),'bis',round(l[-1][0],2),'Lücke A-B ms',[round(u[2]) for u in l],'Umdrehungszeit ms',[round((b[0]-a[0])*1e3) for a,b in zip(l,l[1:])])
