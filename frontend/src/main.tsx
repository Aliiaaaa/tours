import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { App } from './App';
import { GuestProvider } from './store/GuestContext';
import { AccountProvider } from './store/AccountContext';
import './styles.css';

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <GuestProvider>
        <AccountProvider>
          <App />
        </AccountProvider>
      </GuestProvider>
    </BrowserRouter>
  </StrictMode>
);
