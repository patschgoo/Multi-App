#!/usr/bin/env python3
"""MobileSAM ("Genauer antippen") as one small file for the app (2026-12-23).

export_sam.py mobile_sam.pt OUT_FOLDER          run inside a clone of github.com/ChaoningZhang/MobileSAM (Apache-2.0)

Writes enc.onnx (picture 1x3x1024x1024 -> what it shows) and dec.onnx (that + one tapped point -> three answers with
how sure they are). The tap half is written so that OpenCV 4.10 can read it, and both give the same numbers as the
original. Then: pack.py enc.onnx enc.mapk --bits 16, the same with dec, and

    export_sam.py --join dec.mapk enc.mapk mobile-sam.mapk.gz

Half floats give the same masks (20 taps, at least 99 % equal); 8 bits do not.
Needs: pip install torch onnx numpy timm
"""
import gzip
import hashlib
import struct
import sys

if sys.argv[1] == "--join":
    d, e = open(sys.argv[2], "rb").read(), open(sys.argv[3], "rb").read()
    z = gzip.compress(struct.pack("<I", len(d)) + d + e, 9, mtime=0)
    open(sys.argv[4], "wb").write(z)
    print(len(z), hashlib.sha256(z).hexdigest())
    sys.exit()

sys.path.insert(0, ".")
import numpy as np
import torch
import torch.nn as nn
from mobile_sam import sam_model_registry

sam = sam_model_registry["vit_t"](checkpoint=None)
sam.load_state_dict(torch.load(sys.argv[1], weights_only=True))
sam.eval()
sam.requires_grad_(False)


class Dec(nn.Module):
    """one point (pixels of the 1024 square); the second, empty point is fixed"""
    def __init__(self):
        super().__init__(); pe=sam.prompt_encoder
        self.pos=nn.Buffer(pe.point_embeddings[1].weight.data.clone()); self.G=nn.Buffer(pe.pe_layer.positional_encoding_gaussian_matrix.data.clone())
        self.no=nn.Buffer(pe.not_a_point_embed.weight.data[None].clone()); self.dense=nn.Buffer(pe.no_mask_embed.weight.data.reshape(1,-1,1,1).clone()); g=((torch.arange(64)+.5)/64*2-1); self.grid=nn.Buffer(torch.stack([g[None].expand(64,64),g[:,None].expand(64,64)],-1).reshape(4096,2).clone())
        self.d=sam.mask_decoder; self.tok=nn.Buffer(torch.cat([self.d.iou_token.weight,self.d.mask_tokens.weight],0)[None].clone())
    def forward(self,e,p):
        d=self.d; c=2*((p.reshape(1,2)+.5)/1024)-1; c=2*np.pi*(c@self.G); q=(torch.cat([torch.sin(c),torch.cos(c)],-1)+self.pos).reshape(1,1,256)
        t=torch.cat([self.tok,q,self.no],1)
        g=2*np.pi*((self.grid+p.reshape(1,2)*0)@self.G); pp=torch.cat([torch.sin(g),torch.cos(g)],-1).transpose(0,1).reshape(1,256,64,64)
        hs,src=d.transformer(e+self.dense,pp,t)
        up=d.output_upscaling(src.transpose(1,2).reshape(1,256,64,64)).reshape(1,32,65536)
        h=hs.reshape(7,256); parts=torch.split(h,1,0)
        hy=torch.cat([d.output_hypernetworks_mlps[k](parts[k+1]) for k in range(1,4)],0).reshape(1,3,32)
        return (hy@up).reshape(1,3,256,256), d.iou_prediction_head(parts[0]).reshape(1,4)


with torch.no_grad():
    out = sys.argv[2]
    x, p = torch.randn(1, 3, 1024, 1024), torch.tensor([[500.0, 400.0]])
    e = sam.image_encoder(x)
    torch.onnx.export(sam.image_encoder, (x,), out + "/enc.onnx", input_names=["x"], output_names=["e"], opset_version=13, dynamo=False)
    torch.onnx.export(Dec(), (e, p), out + "/dec.onnx", input_names=["e", "p"], output_names=["m", "i"], opset_version=13, dynamo=False)
