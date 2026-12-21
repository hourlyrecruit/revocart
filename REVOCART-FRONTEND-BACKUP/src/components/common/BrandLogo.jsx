import './BrandLogo.css';
import React from 'react';
import {Link} from 'react-router-dom';
import {ShoppingCart,Recycle} from 'lucide-react';
export default function BrandLogo(){return <Link className="brand-logo" to="/" aria-label="RevoCart Home"><span className="brand-mark"><ShoppingCart size={39}/><Recycle size={24}/></span><span><strong>REVO<span>CART</span></strong><small>Buy. Sell. Reuse.</small></span></Link>}
