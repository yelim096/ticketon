import React, { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { performanceService } from '../../services/performanceService';
import scheduleService from '../../services/scheduleService';
import { useAuth } from '../../api/store';
import './Performance.css';

export default function PerformanceDetail() {
  const { id } = useParams();
  const navigate = useNavigate();
  const isAdmin = useAuth((s) => s.user?.role === 'ADMIN');

  const [detail, setDetail] = useState(null);
  const [schedules, setSchedules] = useState([]);
  const [selectedSchedule, setSelectedSchedule] = useState(null);
  const [posterFailed, setPosterFailed] = useState(null);   // 불러오기에 실패한 포스터 주소
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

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
    // 관리자 계정은 예매할 수 없다 (예매 화면은 일반 회원 전용) → 메인으로 보내지 않고 이 자리에서 안내
    if (isAdmin) {
      alert('관리자 계정으로는 예매할 수 없습니다.\n예매는 일반 회원 계정으로 로그인해 주세요.');
      return;
    }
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
            <div className="detail-poster-empty" role="img" aria-label="포스터 없음">
              포스터 준비중
            </div>
          )}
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
                  className={`schedule-btn ${
                    selectedSchedule?.scheduleId === sch.scheduleId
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
    </div>
  );
}