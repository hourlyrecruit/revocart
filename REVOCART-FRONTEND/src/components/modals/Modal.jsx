import React from 'react';
import '../common/LegacyComponents.css';
import './Modal.css';

export default function Modal({ open, onClose, title, children }) {
  if (!open) return null;
  return (
    <div
      className="modal-overlay"
      onClick={onClose}
    >
      <div className="glass-card modal-card" onClick={(e) => e.stopPropagation()}>
        <h3>{title}</h3>
        {children}
      </div>
    </div>
  );
}
