import React,{useState,useEffect} from 'react';
import {RefreshCw} from 'lucide-react';
import {useAuth} from '../../../hooks/useAuth.js';
import CommerceLayout,{Alert,Empty,Status} from '../../../components/common/CommerceLayout.jsx';
import {commerceApi} from '../../../services/commerceService.js';
import {dateText} from '../../../constants/commerceData.js';

export default function WarrantyClaimsPage(){
 const {user}=useAuth();
 const [entitlements,setEntitlements]=useState([]),[claims,setClaims]=useState([]),[loading,setLoading]=useState(true),[error,setError]=useState(''),[message,setMessage]=useState('');
 const [entitlementId,setEntitlementId]=useState(''),[issue,setIssue]=useState(''),[busy,setBusy]=useState(false);
 const load=async()=>{setLoading(true);setError('');try{const [e,c]=await Promise.all([commerceApi.warrantyEntitlements(user),commerceApi.warrantyClaims(user)]);setEntitlements(Array.isArray(e)?e:e?.content||[]);setClaims(Array.isArray(c)?c:c?.content||[]);}catch(e){setError(e.message);}finally{setLoading(false);}};
 useEffect(()=>{load();},[user?.id]);
 const submit=async e=>{e.preventDefault();setBusy(true);setError('');try{await commerceApi.createWarrantyClaim(user,{entitlementId,issueDescription:issue});setMessage('Warranty Claim Submitted.');setIssue('');await load();}catch(e){setError(e.message);}finally{setBusy(false);}};
 return <CommerceLayout pageClass="orders-page" title="Warranty Claims" subtitle="View Entitlements And Submit Warranty Claims"><Alert error={error} message={message}/>
  <section className="panel"><h2>Submit Claim</h2><form onSubmit={submit}><label className="field">Entitlement<select required value={entitlementId} onChange={e=>setEntitlementId(e.target.value)}><option value="">Select Entitlement</option>{entitlements.map(e=><option key={e.id} value={e.id}>{e.id}</option>)}</select></label><label className="field">Issue Description<textarea required value={issue} onChange={e=>setIssue(e.target.value)}/></label><button className="primary-button" disabled={busy} type="submit">{busy?'Submitting...':'Submit Claim'}</button></form></section>
  <section className="panel" style={{marginTop:16}}><h2>My Entitlements</h2>{entitlements.length?entitlements.map(e=><p key={e.id}>{e.id} · expires {e.expiresAt}</p>):<p>No Entitlements.</p>}</section>
  <section className="panel" style={{marginTop:16}}><div className="section-head"><h2>My Claims</h2><button className="outline-button" onClick={load}><RefreshCw size={16}/> Refresh</button></div>
  {loading?<p>Loading...</p>:!claims.length?<Empty title="No Claims" detail="You Have No Warranty Claims." to="/orders" cta="View Orders"/>:<div className="order-list">{claims.map(c=><div className="panel" key={c.id}><h3>{c.claimReference||c.id}</h3><p>{c.issueDescription}</p><Status value={c.status}/><p>{dateText(c.createdAt)}</p></div>)}</div>}</section></CommerceLayout>;
}