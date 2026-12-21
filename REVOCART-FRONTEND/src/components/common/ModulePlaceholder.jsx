import React from 'react';
import './LegacyComponents.css';
import './ModulePlaceholder.css';
import { Link } from 'react-router-dom';
import Header from '../header/Header.jsx';
import Footer from '../footer/Footer.jsx';

export default function ModulePlaceholder({ title, phase }) {
  return (
    <div className="module-placeholder">
      <Header />
      <main className="container placeholder-main">
        <div className="glass-card placeholder-card">
          <span className="placeholder-phase">
            Module Scope: {phase}
          </span>
          <h1 className="placeholder-title">{title}</h1>
          <p className="placeholder-description">
            This Module Route Is Pre-Wired In <code>src/app/routes.jsx</code> And Ready For Feature Implementation.
          </p>
          <Link to="/" className="btn-emerald">
            Back To Storefront
          </Link>
        </div>
      </main>
      <Footer />
    </div>
  );
}
