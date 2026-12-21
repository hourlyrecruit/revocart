import '../../../components/common/UIPrimitives.css';
import './AuthLayout.css';
import React from 'react';
import {Link} from 'react-router-dom';
import {ArrowLeft, ShieldCheck, Recycle} from 'lucide-react';
import BrandLogo from '../../../components/common/BrandLogo.jsx';
import GadgetArt from '../../../components/common/GadgetArt.jsx';
export default function AuthLayout({title,subtitle,children,staff=false,pageClass=""}){return <div className={"auth-shell "+pageClass}><header className="container auth-header"><BrandLogo/><Link to="/" className="outline-button"><ArrowLeft size={17}/> Back To Store</Link></header><main className="container auth-grid"><div className="auth-visual"><div className="visual-copy"><Recycle size={45}/><h2>Better Tech.<br/>A Better Tomorrow.</h2><p>Give Your Gadgets A Second Life.</p></div><GadgetArt art="hero"/><span className="visual-trust"><ShieldCheck size={20}/> {staff?'Restricted Staff Portal':'One Account. More Possibilities.'}</span></div><section className="auth-card panel"><div className="section-head"><h1>{title}</h1></div><p>{subtitle}</p>{children}</section></main></div>}
