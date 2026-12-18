import React from 'react';
import ReactDOM from 'react-dom/client';
import { apiClient } from '@infinityhub/api-client';
import App from './App';
import './index.css';

const configuredApiUrl = (import.meta as any).env?.VITE_API_URL;
if (configuredApiUrl) {
  apiClient.setBaseUrl(configuredApiUrl);
}

const rootElement = document.getElementById('root');
if (!rootElement) {
  throw new Error('Failed to find root element');
}

ReactDOM.createRoot(rootElement).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
);
