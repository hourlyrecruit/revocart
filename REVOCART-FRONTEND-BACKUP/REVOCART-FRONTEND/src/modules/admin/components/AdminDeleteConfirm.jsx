import React from 'react';
import {Trash2} from 'lucide-react';
import './AdminDeleteConfirm.css';
export default function AdminDeleteConfirm({name,description,onCancel,onConfirm,busy}){
 return <div className="admin-delete-confirm" role="alertdialog" aria-modal="false" aria-label={'Delete '+name}><div className="admin-delete-icon"><Trash2 size={22}/></div><div><h3>Delete {name}?</h3><p>{description}</p><div className="actions"><button className="danger-button" disabled={busy} onClick={onConfirm}>{busy?'Deleting...':'Confirm Delete'}</button><button className="outline-button" disabled={busy} onClick={onCancel}>Cancel</button></div></div></div>;
}
