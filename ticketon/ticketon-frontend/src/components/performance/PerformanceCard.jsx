
import React, { useState } from 'react';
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

  // 포스터가 없거나 불러오기에 실패하면 <img> 대신 회색 칸('포스터 준비중')을 보여준다.
  // (onError 에서 src 를 다시 바꾸면, 그 주소도 실패할 때 실패 → 다시 요청이 끝없이 반복됨)
  const imageSrc = poster || posterUrl || '';
  const [failedSrc, setFailedSrc] = useState(null);   // 실패한 주소 (주소가 바뀌면 자동으로 다시 시도)
  const showImage = imageSrc !== '' && failedSrc !== imageSrc;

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
        {showImage ? (
          <img
            src={imageSrc}
            alt={`${title || '공연'} 포스터`}
            loading="lazy"
            onError={() => setFailedSrc(imageSrc)}
          />
        ) : (
          <div className="poster-empty" role="img" aria-label={`${title || '공연'} 포스터 없음`}>
            포스터 준비중
          </div>
        )}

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
