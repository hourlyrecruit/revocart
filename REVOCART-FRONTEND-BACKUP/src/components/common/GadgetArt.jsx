import './GadgetArt.css';
import React,{useState} from 'react';
import {Package} from 'lucide-react';
const regions={hero:[520,125,663,337],video:[520,125,600,337],buy:[294,588,300,189],sell:[923,585,260,193],phone:[75,842,55,71],laptop:[198,849,89,60],camera:[347,847,82,64],console:[489,848,83,62],headphones:[639,839,65,73],tablet:[775,845,81,65],watch:[925,840,65,73],earbuds:[1068,848,65,64]};
export default function GadgetArt({art,imageUrl,className='',alt='Product'}) {
 const [failed,setFailed]=useState(false);
 // Prefer the real backend image URL. If it fails, fall through to bundled art or the branded fallback.
 if(imageUrl&&!failed)return <img className={'gadget-photo '+className} src={imageUrl} alt={alt} loading="lazy" onError={()=>setFailed(true)}/>;
 const r=regions[art];if(!r)return <div role="img" aria-label={alt+' (image unavailable)'} className={'gadget-fallback '+className}><Package size={30} strokeWidth={1.7}/><span className="gf-brand">Revo<span>Cart</span></span><small>Image Unavailable</small></div>;
 const [x,y,w,h]=r;
 return <div aria-hidden="true" className={'gadget-art '+className} style={{aspectRatio:w+'/'+h,backgroundSize:(1199/w*100)+'% '+(1312/h*100)+'%',backgroundPosition:(x/(1199-w)*100)+'% '+(y/(1312-h)*100)+'%'}}/>;
}
