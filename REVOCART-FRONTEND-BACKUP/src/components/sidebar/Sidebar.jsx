import React from 'react';
import '../common/LegacyComponents.css';
import './Sidebar.css';
import { Link } from 'react-router-dom';

export default function Sidebar() {
  return (
    <aside className="glass-card shared-sidebar">
      <h4>Dashboard</h4>
      <ul>
        <li><Link to="/customer">Customer Overview</Link></li>
        <li><Link to="/seller">Seller Hub</Link></li>
        <li><Link to="/reports">Reports</Link></li>
        <li><Link to="/admin">Admin Settings</Link></li>
      </ul>
    </aside>
  );
}
