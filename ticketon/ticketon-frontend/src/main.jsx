import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './App.jsx';

// 공통 스타일 CSS 임포트 (필요 시 경로 확인)
import './styles/reset.css';
import './styles/common.css';

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
);