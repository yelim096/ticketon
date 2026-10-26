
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
  isUpcoming = false,
}) {
  const navigate = useNavigate();

  const handleClick = () => {
    if (id == null || id === '') return;
    navigate(`/performances/${id}`);
  };

  const handleKeyDown = (event) => {
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault();
      handleClick();
    }
  };

  const imageSrc = poster || posterUrl || '/images/default-poster.png';

  const formatDate = (value) => {
    if (!value) return '미정';

    if (/^\d{4}-\d{2}-\d{2}$/.test(value)) {
      return value.replaceAll('-', '.');
    }

    return value;
  };

  return (
    <article
      className="performance-card"
      role="link"
      tabIndex={0}
      aria-label={`${title || '공연'} 상세 정보 보기`}
      onClick={handleClick}
      onKeyDown={handleKeyDown}
    >
      <div className="poster-wrapper">
        <img
          src={imageSrc}
          alt={`${title || '공연'} 포스터`}
          loading="lazy"
          onError={(event) => {
            event.currentTarget.onerror = null;
            event.currentTarget.src = '/images/default-poster.png';
          }}
        />

        {isUpcoming && (
          <span className="badge-upcoming">오픈예정</span>
        )}
      </div>

      <div className="card-info">
        <h3 className="card-title" title={title || '공연명 정보 없음'}>
          {title || '공연명 정보 없음'}
        </h3>

        <p className="card-venue" title={venueName || '공연장 정보 없음'}>
          {venueName || '공연장 정보 없음'}
        </p>

        <p className="card-period">
          {formatDate(startDate)} ~ {formatDate(endDate)}
        </p>
      </div>
    </article>
  );
}
