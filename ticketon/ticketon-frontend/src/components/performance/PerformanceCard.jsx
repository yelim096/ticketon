import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../../api/store';
import wishlistService from '../../services/wishlistService';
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
  const user = useAuth((state) => state.user);

  const [isWished, setIsWished] = useState(false);
  const [wishlistLoading, setWishlistLoading] = useState(false);

  const imageSrc = poster || posterUrl || '';
  const [failedSrc, setFailedSrc] = useState(null);
  const showImage = imageSrc !== '' && failedSrc !== imageSrc;

  // 공연 상세 페이지 이동
  const handleClick = () => {
    if (id == null || id === '') return;
    navigate(`/performances/${id}`);
  };

  // 카드 키보드 접근성
  const handleKeyDown = (event) => {
    if (event.target !== event.currentTarget) return;

    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault();
      handleClick();
    }
  };

  // 로그인 상태일 때만 찜 여부 조회
  useEffect(() => {
    let cancelled = false;

    const loadWishlistStatus = async () => {
      setIsWished(false);

      // 비회원이면 찜 API를 호출하지 않는다.
      if (!user || id == null || id === '') {
        return;
      }

      try {
        const response = await wishlistService.isWished(id);

        if (!cancelled) {
          setIsWished(Boolean(response?.data?.wished));
        }
      } catch (err) {
        if (err.response?.status !== 401 && !cancelled) {
          console.error('찜 여부 조회 실패:', err);
        }

        if (!cancelled) {
          setIsWished(false);
        }
      }
    };

    loadWishlistStatus();

    return () => {
      cancelled = true;
    };
  }, [id, user]);

  // 찜 등록 및 해제
  const handleWishlistToggle = async (event) => {
    event.stopPropagation();

    if (!user) {
      alert('로그인이 필요한 서비스입니다.');
      return;
    }

    if (wishlistLoading || id == null || id === '') return;

    setWishlistLoading(true);

    try {
      const response = isWished
        ? await wishlistService.removeWishlist(id)
        : await wishlistService.addWishlist(id);

      if (!response?.success) {
        throw new Error(response?.message || '찜 처리에 실패했습니다.');
      }

      setIsWished(!isWished);
    } catch (err) {
      if (err.response?.status === 401) {
        alert('로그인이 필요한 서비스입니다.');
        return;
      }

      console.error('찜 처리 실패:', err);

      alert(
        err.response?.data?.message ||
        err.message ||
        '찜 처리 중 오류가 발생했습니다.'
      );
    } finally {
      setWishlistLoading(false);
    }
  };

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
          <div
            className="poster-empty"
            role="img"
            aria-label={`${title || '공연'} 포스터 없음`}
          >
            포스터 준비중
          </div>
        )}

        {isUpcoming && (
          <span className="badge-upcoming">오픈예정</span>
        )}

        <button
          type="button"
          className={`wishlist-heart-btn ${isWished ? 'active' : ''}`}
          onClick={handleWishlistToggle}
          disabled={wishlistLoading}
          aria-label={isWished ? '찜 해제하기' : '찜하기'}
          aria-pressed={isWished}
          title={isWished ? '찜 해제하기' : '찜하기'}
        >
          <svg
            viewBox="0 0 24 24"
            aria-hidden="true"
            className="wishlist-heart-icon"
          >
            <path d="M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1.1-1.1a5.5 5.5 0 0 0-7.8 7.8l1.1 1.1L12 21l7.8-7.5 1.1-1.1a5.5 5.5 0 0 0-.1-7.8Z" />
          </svg>
        </button>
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