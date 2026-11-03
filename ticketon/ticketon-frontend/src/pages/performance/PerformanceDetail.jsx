import React, { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useAuth } from '../../api/store';
import { performanceService } from '../../services/performanceService';
import scheduleService from '../../services/scheduleService';
import wishlistService from '../../services/wishlistService';
import './Performance.css';
import wishlistService from '../../services/wishlistService';

export default function PerformanceDetail() {
  const { id } = useParams();
  const navigate = useNavigate();
  const user = useAuth((state) => state.user);

  // 로그인한 사용자 정보 조회
  const user = useAuth((s) => s.user);
  const [detail, setDetail] = useState(null);
  // 로그인한 사용자 정보 조회
  const user = useAuth((s) => s.user);
  const [schedules, setSchedules] = useState([]);
  const [selectedSchedule, setSelectedSchedule] = useState(null);
  const [posterFailed, setPosterFailed] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [isWished, setIsWished] = useState(false);
  const [wishlistLoading, setWishlistLoading] = useState(false);

  const [activeTab, setActiveTab] = useState('DETAIL');

  // 공연 상세 정보 및 회차 조회
  useEffect(() => {
    let cancelled = false;

    const loadData = async () => {
      setLoading(true);
      setError('');
      setDetail(null);
      setSchedules([]);
      setSelectedSchedule(null);

      try {
        const data = await performanceService.getPerformanceDetail(id);

        if (!cancelled) {
          setDetail(data);
        }
      } catch (err) {
        console.error('공연 상세 정보 조회 실패:', err);

        if (!cancelled) {
          setError('공연 정보를 불러오지 못했습니다.');
        }
      }

      try {
        const today = new Date();
        const nextMonth = new Date();
        nextMonth.setMonth(nextMonth.getMonth() + 3);

        const toLocalDateTime = (date, endOfDay = false) => {
          const year = date.getFullYear();
          const month = String(date.getMonth() + 1).padStart(2, '0');
          const day = String(date.getDate()).padStart(2, '0');
          const time = endOfDay ? '23:59:59' : '00:00:00';

          return `${year}-${month}-${day}T${time}`;
        };

        const data = await scheduleService.getSchedules(
          id,
          toLocalDateTime(today),
          toLocalDateTime(nextMonth, true)
        );

        if (!cancelled) {
          setSchedules(Array.isArray(data) ? data : []);
        }
      } catch (err) {
        console.error('회차 정보 조회 실패:', err);

        if (!cancelled) {
          setSchedules([]);
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    loadData();

    return () => {
      cancelled = true;
    };
  }, [id]);

  // 로그인 상태일 때만 찜 여부 조회
  useEffect(() => {
    let cancelled = false;

    const loadWishlistStatus = async () => {
      setIsWished(false);

      // 비회원이면 찜 API를 호출하지 않는다.
      if (!user || !id) {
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
    event?.stopPropagation();

    if (!user) {
      alert('로그인이 필요한 서비스입니다.');
      return;
    }

    if (wishlistLoading) return;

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

    const date = new Date(value);

    if (Number.isNaN(date.getTime())) return value;

    return date.toLocaleDateString('ko-KR');
  };

  const formatTime = (value) => {
    if (!value) return '';

    const match = value.match(/T(\d{2}):(\d{2})/);

    if (match) {
      return `${match[1]}:${match[2]}`;
    }

    const date = new Date(value);

    if (Number.isNaN(date.getTime())) return '';

    return date.toLocaleTimeString('ko-KR', {
      hour: '2-digit',
      minute: '2-digit',
      hour12: false,
    });
  };

  const handleBooking = () => {
    if (!selectedSchedule) {
      alert('관람하실 회차를 선택해주세요.');
      return;
    }

    navigate(`/schedules/${selectedSchedule.scheduleId}/seats`);
  };

  if (loading) {
    return <div className="loading-spinner">공연 정보를 불러오는 중...</div>;
  }

  if (error || !detail) {
    return (
      <div className="performance-detail-page">
        <p>{error || '공연 정보를 찾을 수 없습니다.'}</p>
        <button onClick={() => navigate(-1)}>이전 페이지</button>
      </div>
    );
  }

  return (
    <div className="performance-detail-page">
      <div className="detail-top-container">
        <div className="detail-poster-wrapper">
          {detail.poster && posterFailed !== detail.poster ? (
            <img
              src={detail.poster}
              alt={detail.prfnm || '공연 포스터'}
              onError={() => setPosterFailed(detail.poster)}
            />
          ) : (
            <div
              className="detail-poster-empty"
              role="img"
              aria-label="포스터 없음"
            >
              포스터 준비중
            </div>
          )}

          <button
            type="button"
            className={`wishlist-heart-btn detail-wishlist-btn ${isWished ? 'active' : ''
              }`}
            onClick={handleWishlistToggle}
            disabled={wishlistLoading}
            aria-pressed={isWished}
            aria-label={isWished ? '찜 해제하기' : '찜하기'}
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

        <div className="detail-info-wrapper">
          <h1 className="detail-title">
            {detail.prfnm || '공연명 정보 없음'}
          </h1>

          <dl className="info-dl">
            <dt>공연 상태</dt>
            <dd>{detail.prfState || '정보 없음'}</dd>

            <dt>장소</dt>
            <dd>{detail.venue?.fcltynm || '공연장 정보 없음'}</dd>

            <dt>공연기간</dt>
            <dd>
              {formatDate(detail.prfpdfrom)} ~ {formatDate(detail.prfpdto)}
            </dd>

            <dt>장르</dt>
            <dd>{detail.genrenm || '정보 없음'}</dd>

            <dt>관람시간</dt>
            <dd>{detail.prfruntime || '미정'}</dd>

            <dt>관람연령</dt>
            <dd>{detail.prfage || '정보 없음'}</dd>

            <dt>가격안내</dt>
            <dd>{detail.pcseguidance || '상세 내용 참조'}</dd>

            <dt>출연진</dt>
            <dd>{detail.prfcast?.trim() || '정보 없음'}</dd>

            <dt>공연단체</dt>
            <dd>{detail.entrpsnmP?.trim() || '정보 없음'}</dd>

            <dt>공연시간 안내</dt>
            <dd>{detail.dtguidance?.trim() || '정보 없음'}</dd>
          </dl>
        </div>

        <div className="booking-sticky-card">
          <h3>관람일 / 회차 선택</h3>

          <div className="schedule-list-box">
            {schedules.length > 0 ? (
              schedules.map((sch) => (
                <button
                  key={sch.scheduleId}
                  type="button"
                  className={`schedule-btn ${selectedSchedule?.scheduleId === sch.scheduleId
                    ? 'active'
                    : ''
                    }`}
                  onClick={() => setSelectedSchedule(sch)}
                >
                  <span>{formatDate(sch.startAt)}</span>
                  <strong>{formatTime(sch.startAt)}</strong>
                </button>
              ))
            ) : (
              <p>조회 가능한 회차가 없습니다.</p>
            )}
          </div>

          <button
            type="button"
            className="btn-primary-red booking-btn"
            onClick={handleBooking}
            disabled={schedules.length === 0 || !selectedSchedule}
          >
            예매하기
          </button>
        </div>
      </div>

      {/* 공연 상세 하단 탭 */}
      <section className="performance-bottom-section">
        <div className="performance-detail-tabs">
          <button
            type="button"
            className={activeTab === 'DETAIL' ? 'active' : ''}
            onClick={() => setActiveTab('DETAIL')}
          >
            상세정보
          </button>

          <button
            type="button"
            className={activeTab === 'CANCEL' ? 'active' : ''}
            onClick={() => setActiveTab('CANCEL')}
          >
            예매취소안내
          </button>
        </div>

        <div className="performance-tab-content">
          {activeTab === 'DETAIL' ? (
            <div className="performance-intro-images">
              {detail.introImages?.length > 0 ? (
                detail.introImages.map((imageUrl, index) => (
                  <img
                    key={`${imageUrl}-${index}`}
                    src={imageUrl}
                    alt={`${detail.prfnm} 상세정보 ${index + 1}`}
                    className="performance-intro-image"
                  />
                ))
              ) : (
                <p className="performance-empty-message">
                  등록된 상세정보 이미지가 없습니다.
                </p>
              )}
            </div>
          ) : (
            <div className="performance-cancel-guide">
              <h3>예매 취소 수수료 안내</h3>
              <p className="cancel-guide-description">
                관람일을 기준으로 취소 시점에 따라 수수료가 적용됩니다.
              </p>

              <table className="cancel-fee-table">
                <thead>
                  <tr>
                    <th>관람일 기준</th>
                    <th>취소 수수료</th>
                  </tr>
                </thead>

                <tbody>
                  <tr>
                    <td>8일 전 이상</td>
                    <td>없음 (전액 환불)</td>
                  </tr>
                  <tr>
                    <td>7일 전 ~ 4일 전</td>
                    <td>카드 결제 금액의 20%</td>
                  </tr>
                  <tr>
                    <td>3일 전 ~ 1일 전 (전날)</td>
                    <td>카드 결제 금액의 30%</td>
                  </tr>
                  <tr>
                    <td>공연 당일, 공연 이후</td>
                    <td>취소 불가</td>
                  </tr>
                </tbody>
              </table>

              <p className="cancel-guide-notice">
                ※ 취소 수수료는 관람일을 기준으로 적용됩니다.
              </p>
            </div>
          )}
        </div>
      </section>
    </div>
  );
}
