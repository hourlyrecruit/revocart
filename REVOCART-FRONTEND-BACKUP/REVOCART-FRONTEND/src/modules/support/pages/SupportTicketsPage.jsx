import React,{useState,useEffect} from 'react';
import {RefreshCw} from 'lucide-react';
import {useAuth} from '../../../hooks/useAuth.js';
import CommerceLayout,{Alert,Empty,Status} from '../../../components/common/CommerceLayout.jsx';
import {commerceApi} from '../../../services/commerceService.js';
import {dateText} from '../../../constants/commerceData.js';

export default function SupportTicketsPage(){
 const {user}=useAuth();
 const [tickets,setTickets]=useState([]),[loading,setLoading]=useState(true),[error,setError]=useState(''),[message,setMessage]=useState('');
 const [subject,setSubject]=useState(''),[category,setCategory]=useState('OTHER'),[description,setDescription]=useState(''),[busy,setBusy]=useState(false);
 const load=async()=>{setLoading(true);setError('');try{const r=await commerceApi.supportTickets(user);setTickets(Array.isArray(r)?r:r?.content||[]);}catch(e){setError(e.message);}finally{setLoading(false);}};
 useEffect(()=>{load();},[user?.id]);
 const submit=async e=>{e.preventDefault();setBusy(true);setError('');try{await commerceApi.createSupportTicket(user,{subject,category,description});setMessage('Support Ticket Created.');setSubject('');setDescription('');await load();}catch(e){setError(e.message);}finally{setBusy(false);}};
 return <CommerceLayout pageClass="orders-page" title="Support Tickets" subtitle="Create And Track Customer Support Requests"><Alert error={error} message={message}/>
  <section className="panel"><h2>Create Ticket</h2><form onSubmit={submit}><label className="field">Subject<input required value={subject} onChange={e=>setSubject(e.target.value)}/></label><label className="field">Category<select value={category} onChange={e=>setCategory(e.target.value)}>{['ORDER','PAYMENT','SELLING','ACCOUNT','PRODUCT','OTHER'].map(c=><option key={c}>{c}</option>)}</select></label><label className="field">Description<textarea required value={description} onChange={e=>setDescription(e.target.value)}/></label><button className="primary-button" disabled={busy} type="submit">{busy?'Submitting...':'Submit Ticket'}</button></form></section>
  <section className="panel" style={{marginTop:16}}><div className="section-head"><h2>My Tickets</h2><button className="outline-button" onClick={load}><RefreshCw size={16}/> Refresh</button></div>
  {loading?<p>Loading...</p>:!tickets.length?<Empty title="No Tickets" detail="You Have No Support Tickets." to="/orders" cta="View Orders"/>:<div className="order-list">{tickets.map(t=><div className="panel" key={t.id}><h3>{t.ticketReference||t.id}</h3><p>{t.subject} · {t.category}</p><Status value={t.status}/><p>{dateText(t.createdAt)}</p></div>)}</div>}</section></CommerceLayout>;
}