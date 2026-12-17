"""Vecteurs SigLIP2 des vignettes (t/*.jpg) et des noms de recettes. Reprise possible. Usage : embed.py img|txt"""
import sys,os,json,gzip,glob,numpy as np,torch,re,urllib.parse,time
from PIL import Image
from transformers import AutoModel,AutoProcessor
M='google/siglip2-so400m-patch14-384' if os.environ.get('BIG') else 'google/siglip2-large-patch16-256'
m=AutoModel.from_pretrained(M,dtype=torch.float16).to('mps').eval(); P=AutoProcessor.from_pretrained(M)
feat=lambda o:(o if torch.is_tensor(o) else o.pooler_output)
nz=lambda x:(x/x.norm(dim=-1,keepdim=True)).float().cpu().numpy().astype('float16')
@torch.no_grad()
def txt(L):
    out=[]
    for i in range(0,len(L),64): out.append(nz(feat(m.get_text_features(**P(text=[x.lower() for x in L[i:i+64]],padding='max_length',max_length=64,truncation=True,return_tensors='pt').to('mps'))).float()))
    return np.concatenate(out)
@torch.no_grad()
def imgs(F):
    ims=[];ok=[]
    for f in F:
        try: ims.append(Image.open(f).convert('RGB')); ok.append(f)
        except Exception: pass
    if not ims: return [],None
    x=P(images=ims,return_tensors='pt'); x={k:(v.to('mps',torch.float16) if v.is_floating_point() else v.to('mps')) for k,v in x.items()}
    return ok,nz(feat(m.get_image_features(**x)).float())
if __name__=='__main__':
    print('échelle',m.logit_scale.exp().item(),m.logit_bias.item())
    K,V=[],[]
    if os.path.exists('img.npz'): z=np.load('img.npz'); K=list(z['k']);V=[z['v']]
    S=set(K); F=[f for f in sorted(glob.glob('t/*.jpg')) if f[2:34] not in S]; print(len(F),'images'); t=time.time()
    for i in range(0,len(F),32):
        ok,v=imgs(F[i:i+32])
        if ok: K+=[f[2:34] for f in ok]; V.append(v)
        if i%1600==0: print(i,round(time.time()-t),flush=True)
    np.savez('img.npz',k=np.array(K),v=np.concatenate(V)); print('fini',len(K))
