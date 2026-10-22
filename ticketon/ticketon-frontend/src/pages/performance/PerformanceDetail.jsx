import React, { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { performanceService } from '../../services/performanceService';
import { scheduleService } from '../../services/scheduleService';
import './Performance.css';

export default function PerformanceDetail() {
  const { id } = useParams();
  const navigate = useNavigate();

  const [detail, setDetail] = useState(null);
  const [schedules, setSchedules] = useState([]);
  const [selectedSchedule, setSelectedSchedule] = useState(null);

  useEffect(() => {
    loadDetail();
    loadSchedules();
  }, [id]);

  const loadDetail = async () => {
    try {
      const data = await performanceService.getPerformanceDetail(id);
      setDetail(data);
    } catch (error) {
      console.error('공연 상세 정보 조회 실패:', error);
    }
  };

  const loadSchedules = async () => {
    try {
      // 오늘부터 한 달간 회차 조회 예시
      const today = new Date().toISOString().split('T')[0];
      const nextMonth = new Date(Date.now() + 30 * 24 * 60 * 60 * 1000).toISOString().split('T')[0];
      const data = await scheduleService.getSchedules(id, today, nextMonth);
      setSchedules(data || []);
    } catch (error) {
      console.error('회차 정보 조회 실패:', error);
    }
  };

  const handleBooking = () => {
    if (!selectedSchedule) {
      alert('관람하실 회차를 선택해주세요.');
      return;
    }
    // 3번 팀원(박지민) 파트인 좌석 선택 페이지로 이동
    navigate(`/schedules/${selectedSchedule.scheduleId}/seats`);
  };

  if (!detail) return <div className="loading-spinner">로딩 중...</div>;

  return (
    <div className="performance-detail-page">
      <div className="detail-top-container">
        <div className="detail-poster-wrapper">
          {/* detail.posterUrl 이 아니라 백엔드가 보내주는 필드명인 detail.poster 로 수정 */}
          <img
            src={detail.poster || detail.posterUrl || '/images/default-poster.png'}
            alt={detail.title}
            onError={(e) => {
              e.target.src = '/images/default-poster.png';
            }}
          />
        </div>

        <div className="detail-info-wrapper">
          <h1 className="detail-title">{detail.title}</h1>
          <dl className="info-dl">
            <dt>장소</dt>
            {/* venue 객체 안의 name을 안전하게 참조 */}
            <dd>{detail.venue?.name || '공연장 정보 참조'}</dd>
            <dt>공연기간</dt>
            <dd>{detail.startDate} ~ {detail.endDate}</dd>
            <dt>관람시간</dt>
            <dd>{detail.runningTime || '미정'}</dd>
            <dt>관람연령</dt>
            <dd>{detail.ageRating || '전체관람가'}</dd>
            <dt>가격안내</dt>
            <dd>{detail.priceGuidance || '상세 내용 참조'}</dd>
          </dl>
        </div>

        {/* 오른쪽 예매 회차 선택 카드 */}
        <div className="booking-sticky-card">
          <h3>관람일 / 회차 선택</h3>
          <div className="schedule-list-box">
            {schedules.map((sch) => (
              <button
                key={sch.scheduleId}
                className={`schedule-btn ${selectedSchedule?.scheduleId === sch.scheduleId ? 'active' : ''}`}
                onClick={() => setSelectedSchedule(sch)}
              >
                <span>{new Date(sch.startAt).toLocaleDateString()}</span>
                <strong>{new Date(sch.startAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</strong>
              </button>
            ))}
          </div>

          <button className="btn-primary-red booking-btn" onClick={handleBooking}>
            예매하기
          </button>
        </div>
      </div>
    </div>
  );
}