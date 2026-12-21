import React,{useCallback,useEffect,useState} from 'react';
import {commerceApi} from '../../../services/commerceService.js';
import {useAuth} from '../../../hooks/useAuth.js';
import CommerceLayout,{Alert} from '../../../components/common/CommerceLayout.jsx';
import AdminManagementNav from '../components/AdminManagementNav.jsx';
import './AdminProductsPage.css';

export default function AdminInventoryPage(){
 const {user}=useAuth();
 const [tab,setTab]=useState('overview');
 const [loading,setLoading]=useState(true);
 const [error,setError]=useState('');
 const [message,setMessage]=useState('');
 const [busy,setBusy]=useState(false);
 const [stats,setStats]=useState(null);
 const [warehouses,setWarehouses]=useState([]);
 const [stock,setStock]=useState([]);
 const [lowStock,setLowStock]=useState([]);
 const [devices,setDevices]=useState([]);
 const [selectedDevice,setSelectedDevice]=useState(null);
 const [warehouseForm,setWarehouseForm]=useState({name:'',code:'',locationType:'WAREHOUSE',storeId:''});
 const [receiptForm,setReceiptForm]=useState({catalogProductId:'',variantKey:'',warehouseId:'',sku:'',quantity:1,supplierName:'',invoiceReference:'',unitCost:'',currency:'INR'});
 const [adjustForm,setAdjustForm]=useState({catalogProductId:'',variantKey:'',warehouseId:'',quantityDelta:0,reason:'Manual stock adjustment.',referenceId:''});
 const [transferForm,setTransferForm]=useState({catalogProductId:'',variantKey:'',fromWarehouseId:'',toWarehouseId:'',quantity:1,note:''});
 const [thresholdForm,setThresholdForm]=useState({catalogProductId:'',variantKey:'',warehouseId:'',threshold:0});
 const [configForm,setConfigForm]=useState({catalogProductId:'',inventoryModel:'QUANTITY',lowStockThreshold:0});
 const [supplierStockForm,setSupplierStockForm]=useState({supplierName:'',invoiceReference:'',warehouseId:'',items:[{catalogProductId:'',sku:'',deviceCategory:'Mobiles',brand:'RevoCart',model:'Sample',conditionGrade:'NEW',quantity:1}]});
 const [moveForm,setMoveForm]=useState({warehouseId:'',reason:''});
 const [inspectForm,setInspectForm]=useState({inspectionResult:'PASSED',inspectionFindings:'',conditionGrade:'NEW',requiresRefurbishment:false});
 const [qualityForm,setQualityForm]=useState({checkType:'VISUAL',result:'PASS',notes:''});
 const [refurbForm,setRefurbForm]=useState({taskType:'CLEANING',notes:''});
 const [scrapForm,setScrapForm]=useState({reason:''});
 const [approveForm,setApproveForm]=useState({catalogProductId:'',sku:''});

 const load=useCallback(async()=>{
  setLoading(true);setError('');try{
   const [s,w,st,ls,dev]=await Promise.all([
    commerceApi.inventoryStats(user).catch(()=>null),
    commerceApi.listWarehouses(user).catch(()=>[]),
    commerceApi.listStock(user).catch(()=>[]),
    commerceApi.lowStock(user).catch(()=>[]),
    commerceApi.listInventoryDevices(user).catch(()=>[]),
   ]);
   setStats(s);setWarehouses(Array.isArray(w)?w:[]);setStock(Array.isArray(st)?st:[]);setLowStock(Array.isArray(ls)?ls:[]);setDevices(Array.isArray(dev)?dev:[]);
  }catch(e){setError(e.message);}finally{setLoading(false);}
 },[user.id]);
 useEffect(()=>{load();},[load]);

 const run=async(fn,msg)=>{setBusy(true);setError('');setMessage('');try{await fn();setMessage(msg);await load();}catch(e){setError(e.message);}finally{setBusy(false);}};
 const enc=encodeURIComponent;

 return <CommerceLayout pageClass="admin-inventory-page" title="Inventory Management" subtitle="Manage Warehouses, Stock, Devices, Receipts, Transfers And Availability.">
  <AdminManagementNav/>
  <Alert error={error} message={message}/>
    <div className="actions" style={{marginBottom:12}}>
   {['overview','warehouses','stock','devices','actions'].map(t=><button key={t} className={tab===t?'primary-button':'outline-button'} onClick={()=>setTab(t)}>{t.toUpperCase()}</button>)}
   <button className="outline-button" onClick={load}><span>Refresh</span></button>
  </div>
  {loading?<section className="panel">Loading Inventory...</section>:<>
   {tab==='overview'&&<section className="panel">
    <h2>Inventory Stats</h2>
    {!stats?<p>No Stats Available.</p>:<div className="admin-inventory-summary">
     {[
      ['Total Devices',stats.totalDevices],
      ['Available Devices',stats.availableDevices],
      ['Intake Pending',stats.intakePendingDevices],
      ['In Refurbishment',stats.inRefurbishmentDevices],
      ['Quality Approval',stats.qualityApprovalDevices],
      ['Reserved',stats.reservedDevices],
      ['Sold',stats.soldDevices],
      ['Scrapped',stats.scrappedDevices],
      ['Supplier Stock',stats.supplierStockDevices],
      ['Acquired',stats.acquiredDevices],
      ['On Hand (Qty)',stats.quantityStockOnHand],
      ['Reserved (Qty)',stats.quantityStockReserved],
      ['Available (Qty)',stats.quantityStockAvailable],
      ['Low Stock Items',stats.lowStockItemCount],
      ['Available Cost Value',stats.availableInventoryCostValue],
      ['Acquired Cost Value',stats.acquiredInventoryCostValue],
     ].map(([label,value])=><div className="panel" key={label}><strong>{value??0}</strong><span>{label}</span></div>)}
    </div>}
    {stats?.statusCounts&&<div className="panel" style={{marginTop:12}}>
     <h3>Status Counts</h3>
     <div className="admin-inventory-summary">{Object.entries(stats.statusCounts).map(([k,v])=><div className="panel" key={k}><strong>{v}</strong><span>{k.replace(/_/g,' ')}</span></div>)}</div>
    </div>}
    <h2>Low Stock</h2>
    {!lowStock.length?<p>No Low Stock Items.</p>:<div className="admin-inventory-lowstock">{lowStock.map((s,i)=><div className="panel" key={i}>
     <strong>Low Stock</strong>
     <span>Product: {s.catalogProductId||'—'}</span>
     <span>Warehouse: {s.warehouseId||'—'}</span>
     <span>Available: {s.availableQuantity ?? s.availableUnits ?? 0}</span>
     <span>Threshold: {s.effectiveLowStockThreshold ?? s.lowStockThreshold ?? 0}</span>
    </div>)}</div>}
   </section>}
   {tab==='warehouses'&&<section className="panel">
    <h2>Warehouses</h2>
    <form onSubmit={e=>{e.preventDefault();run(()=>commerceApi.createWarehouse(user,{name:warehouseForm.name,code:warehouseForm.code,locationType:warehouseForm.locationType,storeId:warehouseForm.storeId||null}),'Warehouse Created.');}} className="actions" style={{flexWrap:'wrap',gap:8}}>
     <label className="field">Name<input value={warehouseForm.name} onChange={e=>setWarehouseForm({...warehouseForm,name:e.target.value})} required/></label>
     <label className="field">Code<input value={warehouseForm.code} onChange={e=>setWarehouseForm({...warehouseForm,code:e.target.value})}/></label>
     <label className="field">Type<select value={warehouseForm.locationType} onChange={e=>setWarehouseForm({...warehouseForm,locationType:e.target.value})}><option value="WAREHOUSE">WAREHOUSE</option><option value="STORE">STORE</option></select></label>
     <label className="field">Store ID (optional)<input value={warehouseForm.storeId} onChange={e=>setWarehouseForm({...warehouseForm,storeId:e.target.value})}/></label>
     <button className="green-button" disabled={busy} type="submit">Create Warehouse</button>
    </form>
    <ul>{warehouses.map(w=><li key={w.id}>{w.name} · {w.code} · {w.locationType} · store {w.storeId||'—'} · active {String(w.active)}</li>)}</ul>
   </section>}
   {tab==='stock'&&<section className="panel">
    <h2>Quantity Stock</h2>
    <ul>{stock.map((s,i)=><li key={i}>{s.catalogProductId} · {s.variantKey||''} · {s.warehouseId} · on hand {s.onHandQuantity} · reserved {s.reservedQuantity} · available {s.availableQuantity}</li>)}</ul>
    <h2>Low Stock</h2>
    <ul>{lowStock.map((s,i)=><li key={i}>{s.catalogProductId} · {s.warehouseId} · available {s.availableQuantity ?? s.availableUnits} · threshold {s.effectiveLowStockThreshold ?? s.lowStockThreshold}</li>)}</ul>
   </section>}
   {tab==='devices'&&<section className="panel">
    <h2>Serialized Devices</h2>
    <ul>{devices.map(d=><li key={d.id}>{d.id} · {d.status} · {d.conditionGrade} · {d.sourceType} · catalog {d.catalogProductId||'—'} · warehouse {d.warehouse?.id||'—'}
     <div className="actions" style={{marginTop:4}}>
      <button className="outline-button" onClick={async()=>{try{const detail=await commerceApi.getInventoryDevice(user,d.id);setSelectedDevice(detail);}catch(e){setError(e.message);}}}>View</button>
      <button className="outline-button" disabled={busy} onClick={()=>run(()=>commerceApi.approveDevice(user,d.id,{catalogProductId:approveForm.catalogProductId||d.catalogProductId,sku:approveForm.sku||undefined}),'Device Approved.')}>Approve</button>
      <button className="danger-button" disabled={busy} onClick={()=>run(()=>commerceApi.scrapDevice(user,d.id,{reason:scrapForm.reason||'Scrapped by admin'}),'Device Scrapped.')}>Scrap</button>
     </div>
    </li>)}</ul>
    {selectedDevice&&<div className="panel"><h3>Device Detail</h3><pre style={{whiteSpace:'pre-wrap'}}>{JSON.stringify(selectedDevice,null,2)}</pre></div>}
    <div className="actions" style={{flexWrap:'wrap',gap:8,marginTop:8}}>
     <label className="field">Catalog Product ID For Approval<input value={approveForm.catalogProductId} onChange={e=>setApproveForm({...approveForm,catalogProductId:e.target.value})}/></label>
     <label className="field">SKU (optional)<input value={approveForm.sku} onChange={e=>setApproveForm({...approveForm,sku:e.target.value})}/></label>
     <label className="field">Scrap Reason<input value={scrapForm.reason} onChange={e=>setScrapForm({...scrapForm,reason:e.target.value})}/></label>
    </div>
   </section>}
   {tab==='actions'&&<section className="panel">
    <h2>Quantity Receipt</h2>
    <form onSubmit={e=>{e.preventDefault();run(()=>commerceApi.createStockReceipt(user,{catalogProductId:receiptForm.catalogProductId,variantKey:receiptForm.variantKey||'',warehouseId:receiptForm.warehouseId||null,sku:receiptForm.sku||null,quantity:Number(receiptForm.quantity),supplierName:receiptForm.supplierName,invoiceReference:receiptForm.invoiceReference||null,unitCost:receiptForm.unitCost?Number(receiptForm.unitCost):null,currency:receiptForm.currency}),'Receipt Recorded.');}} className="actions" style={{flexWrap:'wrap',gap:8}}>
     {['catalogProductId','variantKey','warehouseId','sku','quantity','supplierName','invoiceReference','unitCost','currency'].map(k=><label className="field" key={k}>{k}<input value={receiptForm[k]} onChange={e=>setReceiptForm({...receiptForm,[k]:e.target.value})} required={k==='catalogProductId'||k==='quantity'||k==='supplierName'}/></label>)}
     <button className="green-button" disabled={busy} type="submit">Record Receipt</button>
    </form>
    <h2>Adjustment</h2>
    <form onSubmit={e=>{e.preventDefault();run(()=>commerceApi.adjustStock(user,{catalogProductId:adjustForm.catalogProductId,variantKey:adjustForm.variantKey||'',warehouseId:adjustForm.warehouseId||null,quantityDelta:Number(adjustForm.quantityDelta),reason:adjustForm.reason,referenceId:adjustForm.referenceId||null}),'Adjustment Recorded.');}} className="actions" style={{flexWrap:'wrap',gap:8}}>
     {['catalogProductId','variantKey','warehouseId','quantityDelta','reason','referenceId'].map(k=><label className="field" key={k}>{k}<input value={adjustForm[k]} onChange={e=>setAdjustForm({...adjustForm,[k]:e.target.value})} required={k==='catalogProductId'||k==='quantityDelta'}/></label>)}
     <button className="green-button" disabled={busy} type="submit">Adjust Stock</button>
    </form>
    <h2>Transfer</h2>
    <form onSubmit={e=>{e.preventDefault();run(()=>commerceApi.transferStock(user,{catalogProductId:transferForm.catalogProductId,variantKey:transferForm.variantKey||'',fromWarehouseId:transferForm.fromWarehouseId,toWarehouseId:transferForm.toWarehouseId,quantity:Number(transferForm.quantity),note:transferForm.note||null}),'Transfer Completed.');}} className="actions" style={{flexWrap:'wrap',gap:8}}>
     {['catalogProductId','variantKey','fromWarehouseId','toWarehouseId','quantity','note'].map(k=><label className="field" key={k}>{k}<input value={transferForm[k]} onChange={e=>setTransferForm({...transferForm,[k]:e.target.value})} required={k==='catalogProductId'||k==='fromWarehouseId'||k==='toWarehouseId'||k==='quantity'}/></label>)}
     <button className="green-button" disabled={busy} type="submit">Transfer Stock</button>
    </form>
    <h2>Threshold</h2>
    <form onSubmit={e=>{e.preventDefault();run(()=>commerceApi.setStockThreshold(user,{catalogProductId:thresholdForm.catalogProductId,variantKey:thresholdForm.variantKey||'',warehouseId:thresholdForm.warehouseId||null,lowStockThreshold:Number(thresholdForm.threshold)}),'Threshold Set.');}} className="actions" style={{flexWrap:'wrap',gap:8}}>
     {['catalogProductId','variantKey','warehouseId','threshold'].map(k=><label className="field" key={k}>{k}<input value={thresholdForm[k]} onChange={e=>setThresholdForm({...thresholdForm,[k]:e.target.value})} required={k==='catalogProductId'}/></label>)}
     <button className="green-button" disabled={busy} type="submit">Set Threshold</button>
    </form>
    <h2>Product Config</h2>
    <form onSubmit={e=>{e.preventDefault();run(()=>commerceApi.setProductConfig(user,configForm.catalogProductId,{inventoryModel:configForm.inventoryModel,lowStockThreshold:Number(configForm.lowStockThreshold)}),'Config Saved.');}} className="actions" style={{flexWrap:'wrap',gap:8}}>
     <label className="field">Catalog Product ID<input value={configForm.catalogProductId} onChange={e=>setConfigForm({...configForm,catalogProductId:e.target.value})} required/></label>
     <label className="field">Inventory Model<select value={configForm.inventoryModel} onChange={e=>setConfigForm({...configForm,inventoryModel:e.target.value})}><option value="QUANTITY">QUANTITY</option><option value="SERIALIZED">SERIALIZED</option></select></label>
     <label className="field">Low Stock Threshold<input type="number" value={configForm.lowStockThreshold} onChange={e=>setConfigForm({...configForm,lowStockThreshold:e.target.value})}/></label>
     <button className="green-button" disabled={busy} type="submit">Save Config</button>
    </form>
    <h2>Serialized Supplier Stock</h2>
    <form onSubmit={e=>{e.preventDefault();run(()=>commerceApi.createSupplierStock(user,{supplierName:supplierStockForm.supplierName,invoiceReference:supplierStockForm.invoiceReference||null,warehouseId:supplierStockForm.warehouseId||null,items:supplierStockForm.items}),'Supplier Stock Recorded.');}} className="actions" style={{flexWrap:'wrap',gap:8}}>
     <label className="field">Supplier Name<input value={supplierStockForm.supplierName} onChange={e=>setSupplierStockForm({...supplierStockForm,supplierName:e.target.value})} required/></label>
     <label className="field">Invoice Reference<input value={supplierStockForm.invoiceReference} onChange={e=>setSupplierStockForm({...supplierStockForm,invoiceReference:e.target.value})}/></label>
     <label className="field">Warehouse ID<input value={supplierStockForm.warehouseId} onChange={e=>setSupplierStockForm({...supplierStockForm,warehouseId:e.target.value})}/></label>
     <label className="field">Units JSON<textarea value={JSON.stringify(supplierStockForm.items)} onChange={e=>{try{setSupplierStockForm({...supplierStockForm,items:JSON.parse(e.target.value)});}catch{}}} rows={4}/></label>
     <button className="green-button" disabled={busy} type="submit">Record Supplier Stock</button>
    </form>
    <h2>Device Lifecycle Actions</h2>
    <div className="actions" style={{flexWrap:'wrap',gap:8}}>
     <label className="field">Device ID<input id="devId" placeholder="device uuid"/></label>
     <label className="field">Catalog Product ID<input id="devCatalog" placeholder="optional"/></label>
     <label className="field">Warehouse ID<input id="devWarehouse" placeholder="warehouse uuid"/></label>
     <label className="field">Reason<input id="devReason" placeholder="reason"/></label>
    </div>
    <div className="actions" style={{marginTop:8}}>
     <button className="outline-button" disabled={busy} onClick={()=>{const id=document.getElementById('devId').value;run(()=>commerceApi.inspectDevice(user,id,{inspectionResult:inspectForm.inspectionResult,inspectionFindings:inspectForm.inspectionFindings,conditionGrade:inspectForm.conditionGrade,requiresRefurbishment:inspectForm.requiresRefurbishment}),'Inspection Recorded.');}}>Inspect</button>
     <button className="outline-button" disabled={busy} onClick={()=>{const id=document.getElementById('devId').value;run(()=>commerceApi.qualityCheckDevice(user,id,{checkType:qualityForm.checkType,result:qualityForm.result,notes:qualityForm.notes}),'Quality Check Recorded.');}}>Quality Check</button>
     <button className="outline-button" disabled={busy} onClick={()=>{const id=document.getElementById('devId').value;run(()=>commerceApi.startRefurbishment(user,id,{taskType:refurbForm.taskType,notes:refurbForm.notes}),'Refurbishment Started.');}}>Start Refurbishment</button>
     <button className="outline-button" disabled={busy} onClick={()=>{const id=document.getElementById('devId').value;run(()=>commerceApi.completeRefurbishment(user,id,{notes:refurbForm.notes}),'Refurbishment Completed.');}}>Complete Refurbishment</button>
     <button className="outline-button" disabled={busy} onClick={()=>{const id=document.getElementById('devId').value;const catalog=document.getElementById('devCatalog').value;const sku=approveForm.sku;run(()=>commerceApi.approveDevice(user,id,{catalogProductId:catalog||undefined,sku:sku||undefined}),'Device Approved.');}}>Approve</button>
     <button className="outline-button" disabled={busy} onClick={()=>{const id=document.getElementById('devId').value;const wh=document.getElementById('devWarehouse').value;run(()=>commerceApi.moveDevice(user,id,{warehouseId:wh,note:document.getElementById('devReason').value||'Moved by admin'}),'Device Moved.');}}>Move</button>
     <button className="danger-button" disabled={busy} onClick={()=>{const id=document.getElementById('devId').value;run(()=>commerceApi.scrapDevice(user,id,{reason:document.getElementById('devReason').value||'Scrapped by admin'}),'Device Scrapped.');}}>Scrap</button>
    </div>
    <div className="actions" style={{flexWrap:'wrap',gap:8,marginTop:8}}>
     <label className="field">Inspection Result<select value={inspectForm.inspectionResult} onChange={e=>setInspectForm({...inspectForm,inspectionResult:e.target.value})}><option>PASSED</option><option>FAILED</option></select></label>
     <label className="field">Findings<input value={inspectForm.inspectionFindings} onChange={e=>setInspectForm({...inspectForm,inspectionFindings:e.target.value})}/></label>
     <label className="field">Condition Grade<select value={inspectForm.conditionGrade} onChange={e=>setInspectForm({...inspectForm,conditionGrade:e.target.value})}><option>NEW</option><option>USED</option><option>GRADE_A</option><option>GRADE_B</option><option>GRADE_C</option></select></label>
     <label className="field">Check Type<input value={qualityForm.checkType} onChange={e=>setQualityForm({...qualityForm,checkType:e.target.value})}/></label>
     <label className="field">Result<select value={qualityForm.result} onChange={e=>setQualityForm({...qualityForm,result:e.target.value})}><option>PASS</option><option>FAIL</option></select></label>
     <label className="field">Quality Notes<input value={qualityForm.notes} onChange={e=>setQualityForm({...qualityForm,notes:e.target.value})}/></label>
     <label className="field">Task Type<input value={refurbForm.taskType} onChange={e=>setRefurbForm({...refurbForm,taskType:e.target.value})}/></label>
     <label className="field">Refurb Notes<input value={refurbForm.notes} onChange={e=>setRefurbForm({...refurbForm,notes:e.target.value})}/></label>
    </div>
   </section>}
  </>}
 </CommerceLayout>;
}
