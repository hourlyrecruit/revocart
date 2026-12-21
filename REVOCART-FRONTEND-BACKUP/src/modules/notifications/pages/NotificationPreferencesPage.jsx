import React,{useState,useEffect} from 'react';
import {RefreshCw} from 'lucide-react';
import {useAuth} from '../../../hooks/useAuth.js';
import CommerceLayout,{Alert,Empty} from '../../../components/common/CommerceLayout.jsx';
import {commerceApi} from '../../../services/commerceService.js';

export default function NotificationPreferencesPage(){
 const {user}=useAuth();
 const [prefs,setPrefs]=useState([]),[loading,setLoading]=useState(true),[error,setError]=useState(''),[message,setMessage]=useState('');
 const [eventCategory,setEventCategory]=useState('ORDER_UPDATES'),[channel,setChannel]=useState('EMAIL'),[enabled,setEnabled]=useState(true),[busy,setBusy]=useState(false);
 const load=async()=>{setLoading(true);setError('');try{const r=await commerceApi.notificationPreferences(user);setPrefs(Array.isArray(r)?r:r?.content||[]);}catch(e){setError(e.message);}finally{setLoading(false);}};
 useEffect(()=>{load();},[user?.id]);
 const submit=async e=>{e.preventDefault();setBusy(true);setError('');try{await commerceApi.saveNotificationPreference(user,{eventCategory,channel,enabled});setMessage('Preference Saved.');await load();}catch(e){setError(e.message);}finally{setBusy(false);}};
 return <CommerceLayout pageClass="orders-page" title="Notification Preferences" subtitle="Manage Your Notification Channels"><Alert error={error} message={message}/>
  <section className="panel"><h2>Save Preference</h2><form onSubmit={submit}><label className="field">Event Category<input required value={eventCategory} onChange={e=>setEventCategory(e.target.value)}/></label><label className="field">Channel<input required value={channel} onChange={e=>setChannel(e.target.value)}/></label><label className="field">Enabled<select value={String(enabled)} onChange={e=>setEnabled(e.target.value==='true')}><option value="true">Enabled</option><option value="false">Disabled</option></select></label><button className="primary-button" disabled={busy} type="submit">{busy?'Saving...':'Save Preference'}</button></form></section>
  <section className="panel" style={{marginTop:16}}><div className="section-head"><h2>My Preferences</h2><button className="outline-button" onClick={load}><RefreshCw size={16}/> Refresh</button></div>
  {loading?<p>Loading...</p>:!prefs.length?<Empty title="No Preferences" detail="You Have No Notification Preferences." to="/" cta="Home"/>:<div className="order-list">{prefs.map(p=><div className="panel" key={p.id}><p>{p.eventCategory} · {p.channel}</p><p>{p.enabled?'Enabled':'Disabled'}</p></div>)}</div>}</section></CommerceLayout>;
}