import React from 'react';
import './Navbar.css';
import { NavLink } from 'react-router-dom';

export default function Navbar() {
  const links = [
    { to: '/', label: 'Home' },
    { to: '/products', label: 'Products' },
    { to: '/categories', label: 'Categories' },
    { to: '/orders', label: 'Orders' },
  ];

  return (
    <nav className="shared-navbar">
      {links.map((l) => (
        <NavLink key={l.to} to={l.to} className="shared-navbar-link">
          {l.label}
        </NavLink>
      ))}
    </nav>
  );
}
