import React from 'react';
import { useNavigate } from 'react-router-dom';
import './PerformanceCard.css';

export default function PerformanceCard({
  id,
  title,
  posterUrl,
  poster, 
  startDate,
  endDate,
  venueName,
  isUpcoming,
}) {
  const navigate = useNavigate();

  const handleClick = () => {
    navigate(`/performances/${id}`);
  };

  // 💡 수정 포인트: 서버가 주는 'poster'를 먼저 확인하고, 없으면 'posterUrl'을 확인합니다.
  const imageSrc = poster || posterUrl || '/images/default-poster.png';

  return (
    <div className="performance-card" onClick={handleClick}>
      <div className="poster-wrapper">
        <img
          src={imageSrc}
          alt={title}
          onError={(e) => {
            e.target.src = 'https://via.placeholder.com/200x280?text=No+Image';
          }}
        />
        {isUpcoming && <span className="badge-upcoming">오픈예정</span>}
      </div>
      <div className="card-info">
        <h4 className="card-title">{title}</h4>
        <p className="card-venue">{venueName || '공연장 정보 없음'}</p>
        <p className="card-period">
          {startDate} ~ {endDate}
        </p>
      </div>
    </div>
  );
}