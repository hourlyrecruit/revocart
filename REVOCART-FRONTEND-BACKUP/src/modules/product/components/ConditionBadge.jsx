import React from 'react';
import './ConditionBadge.css';

// Uses the real product type/kind supplied by the API (NEW | REFURBISHED | USED).
// No grade is invented when the backend does not provide one.
export const conditionOf = product => {
 const raw = String(product?.kind || product?.productType || '').trim().toUpperCase();
 if (raw === 'USED') return {key: 'used', label: 'Used'};
 if (raw === 'REFURBISHED') return {key: 'refurb', label: 'Refurbished'};
 if (raw === 'NEW') return {key: 'new', label: 'New'};
 return null;
};

export default function ConditionBadge({product, className = ''}) {
 const c = conditionOf(product);
 if (!c) return null;
 return <span className={('condition-badge condition-' + c.key + ' ' + className).trim()}>{c.label}</span>;
}
