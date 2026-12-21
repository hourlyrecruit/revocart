import React,{useCallback,useEffect,useState} from 'react';
import {Link} from 'react-router-dom';
import {Package,Truck,RefreshCw,Search,LogOut} from 'lucide-react';
import {useAuth} from '../../../hooks/useAuth.js';
import {commerceApi} from '../../../services/commerceService.js';
import {money,labelStatus} from '../../../constants/commerceData.js';
import CommerceLayout,{Alert} from '../../../components/common/CommerceLayout.jsx';
import AdminManagementNav from '../components/AdminManagementNav.jsx';
import './AdminOrdersPage.css';
export default function AdminFulfillmentPage(){
 const {user,logout}=useAuth();
 const [orders,setOrders]=useState([]),[loading,setLoading]=useState(true),[error,setError]=useState(''),[message,setMessage]=useState('');
 const [search,setSearch]=useState(''),[selected,setSelected]=useState(null),[busy,setBusy]=useState(false);
 const [shipments,setShipments]=useState([]),[cancellations,setCancellations]=useState([]),[invoice,setInvoice]=useState(null);
 const [invReason,setInvReason]=useState(''),[noteAmount,setNoteAmount]=useState(''),[noteReason,setNoteReason]=useState('');
 const [gst,setGst]=useState(null);
 const loadOrders=useCallback(async()=>{setLoading(true);setError('');try{const page=await commerceApi.list(user,true);setOrders(Array.isArray(page)?page:page?.content||page||[]);}catch(e){setError(e.message);}finally{setLoading(false);}},[user.id]);
 useEffect(()=>{loadOrders();},[loadOrders]);
 const select=async(id)=>{setSelected(id);setShipments([]);setCancellations([]);setInvoice(null);try{setShipments(await commerceApi.adminShipments(user,id));setCancellations(await commerceApi.adminCancellations(user,id));setInvoice(await commerceApi.adminInvoice(user,id).catch(()=>null));}catch(e){setError(e.message);}};
 const o=orders.find(x=>x.id===selected);
 const run=async(fn,msg)=>{setBusy(true);setError('');setMessage('');try{await fn();setMessage(msg);await loadOrders();if(selected)await select(selected);}catch(e){setError(e.message);}finally{setBusy(false);}};
 return <CommerceLayout pageClass="admin-orders-page" title="Order Fulfillment" subtitle="Manage Shipments, Partial Cancellations, Refunds, Invoices And GST."><AdminManagementNav quickActions/>
 <div className="actions" style={{marginBottom:16}}><Link className="outline-button" to="/admin/orders">Order Management</Link><Link className="outline-button" to="/reports">Sales Reports</Link></div>
 <Alert error={error} message={message}/>
  <section className="panel"><div className="section-head"><h2>Orders</h2><button className="outline-button" onClick={loadOrders}><RefreshCw size={16}/> Refresh</button></div>
 <div className="admin-filters"><label className="field">Search<input value={search} onChange={e=>setSearch(e.target.value)} placeholder="Order ID Or Buyer"/></label></div>
 <div className="table-scroll"><table><thead><tr>{['Order ID','Buyer','Total','Status','Payment',''].map(h=><th key={h}>{h}</th>)}</tr></thead><tbody>
 {loading?<tr><td colSpan={6}>Loading...</td></tr>:orders.filter(x=>[x.id,x.buyerName,x.status].some(v=>String(v).toLowerCase().includes(search.toLowerCase()))).map(x=><tr key={x.id}><td>{x.id}</td><td>{x.buyerName||'—'}</td><td>{money(x.total)}</td><td>{labelStatus(x.status)}</td><td>{labelStatus(x.paymentStatus)}</td><td><button className="outline-button" onClick={()=>select(x.id)}>Open</button></td></tr>)}
 </tbody></table></div></section>
 {selected&&o&&<section className="panel" style={{marginTop:16}}>
 <h2>Order {selected}</h2>
 <div className="actions" style={{marginBottom:12}}>
  <button className="primary-button" disabled={busy} onClick={()=>run(()=>commerceApi.adminAdvance(user,selected,'PACKED','Packed by admin'),'Order Advanced.')}>Advance To Packed</button>
  <button className="outline-button" disabled={busy} onClick={()=>run(()=>commerceApi.issueInvoice(user,selected),'Invoice Issued.')}>Issue Invoice</button>
  <button className="outline-button" disabled={busy} onClick={async()=>{setBusy(true);try{setGst(await commerceApi.gstReport(user));}catch(e){setError(e.message);}finally{setBusy(false);}}}>GST Report</button>
 </div>
 {invoice&&<div className="panel"><h3>Invoice {invoice.invoiceNumber||invoice.id} · {invoice.status}</h3>
  <label className="field">Cancel Reason<input value={invReason} onChange={e=>setInvReason(e.target.value)} placeholder="Reason"/></label>
  <div className="actions" style={{marginBottom:8}}>
   <button className="outline-button" disabled={busy} onClick={()=>run(()=>commerceApi.cancelInvoice(user,invoice.id||invoice.invoiceId,invReason||'Cancelled by admin'),'Invoice Cancelled.')}>Cancel Invoice</button>
  </div>
  <label className="field">Note Amount<input type="number" value={noteAmount} onChange={e=>setNoteAmount(e.target.value)}/></label>
  <label className="field">Note Reason<input value={noteReason} onChange={e=>setNoteReason(e.target.value)}/></label>
  <div className="actions">
   <button className="outline-button" disabled={busy} onClick={()=>run(()=>commerceApi.creditNote(user,invoice.id||invoice.invoiceId,{amount:Number(noteAmount),cgstAmount:0,sgstAmount:0,igstAmount:0,reason:noteReason}),'Credit Note Issued.')}>Issue Credit Note</button>
   <button className="outline-button" disabled={busy} onClick={()=>run(()=>commerceApi.debitNote(user,invoice.id||invoice.invoiceId,{amount:Number(noteAmount),cgstAmount:0,sgstAmount:0,igstAmount:0,reason:noteReason}),'Debit Note Issued.')}>Issue Debit Note</button>
  </div></div>}
 <h3>Shipments</h3>
 {shipments.length?shipments.map(s=><div key={s.id} className="panel"><p>{s.id} · {labelStatus(s.status)} · {s.courierProvider||'—'} {s.trackingNumber||''}</p>
  <div className="actions">
   <button className="outline-button" disabled={busy} onClick={()=>run(()=>commerceApi.updateShipment(user,s.id,{status:'DISPATCHED',manualTrackingNote:'Dispatched'}),'Shipment Updated.')}>Mark Dispatched</button>
   <button className="outline-button" disabled={busy} onClick={()=>run(()=>commerceApi.updateShipment(user,s.id,{status:'DELIVERED',manualTrackingNote:'Delivered'}),'Shipment Delivered.')}>Mark Delivered</button>
  </div></div>):<p>No Shipments.</p>}
 <div className="actions" style={{marginBottom:12}}>
  <button className="green-button" disabled={busy} onClick={()=>run(()=>commerceApi.createShipment(user,selected,{storeId:null,fulfillmentType:'DELIVERY',courierProvider:'Manual',trackingNumber:'TRK-'+Date.now(),shippingFee:0,subsidyAmount:0,items:[]}),'Shipment Created.')}>Create Shipment</button>
 </div>
 <h3>Cancellations</h3>
 {cancellations.length?cancellations.map(c=><div key={c.id} className="panel"><p>{c.id} · {labelStatus(c.status)} · Refund {labelStatus(c.refundStatus||'NOT_REQUESTED')}</p>
  {c.refundStatus==='REFUND_PENDING'&&<button className="outline-button" disabled={busy} onClick={()=>run(()=>commerceApi.retryRefund(user,c.id),'Refund Retried.')}>Retry Refund</button>}</div>):<p>No Cancellations.</p>}
 <h3>Partial Cancel Items</h3>
 <button className="danger-button" disabled={busy} onClick={()=>run(()=>commerceApi.adminCancelItems(user,selected,{items:[],reason:'Admin partial cancel'}),'Items Cancelled.')}>Cancel Selected Items</button>
 {gst&&<div className="panel" style={{marginTop:12}}><h3>GST Summary</h3><pre>{JSON.stringify(gst,null,2)}</pre></div>}
 </section>}
 </CommerceLayout>;
}