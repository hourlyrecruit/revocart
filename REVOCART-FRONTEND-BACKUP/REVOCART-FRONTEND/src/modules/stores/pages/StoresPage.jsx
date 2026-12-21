import React,{useEffect,useState} from 'react';
import {Navigation,Store} from 'lucide-react';
import CommerceLayout,{Alert,Empty} from '../../../components/common/CommerceLayout.jsx';
import {marketApi} from '../../../services/marketplaceService.js';
import './StoresPage.css';
export default function StoresPage(){const [stores,setStores]=useState([]),[q,setQ]=useState(''),[error,setError]=useState('');useEffect(()=>{marketApi.stores().then(setStores).catch(e=>setError(e.message));},[]);
 const filtered=stores.filter(s=>[s.name,s.area,s.city,s.address,s.stock,s.services].join(' ').toLowerCase().includes(q.toLowerCase()));
 return <CommerceLayout pageClass="stores-page" title="Find Offline Stores" subtitle="Explore RevoCart Store And Service Center Locations."><Alert error={error}/><div className="panel"><label className="field">Search By City, Locality Or Product<input value={q} onChange={e=>setQ(e.target.value)} placeholder="Example: Bengaluru, Yelahanka, Mobiles"/></label></div><div className="store-grid">{filtered.map(s=><article className="panel store-card" key={s.id}><Store size={32}/><h2>{s.name}</h2><p>{s.address}</p><p>{s.hours}</p><p>Services: {s.services}</p><div className="actions"><a className="outline-button" target="_blank" rel="noopener noreferrer" href={'https://www.google.com/maps/search/?api=1&query='+encodeURIComponent(s.address)}><Navigation size={16}/> Directions</a></div></article>)}</div>{!filtered.length&&<Empty title="No Matching Stores" detail="Try Another City Or Locality." to="/stores" cta="All Stores"/>}</CommerceLayout>}
