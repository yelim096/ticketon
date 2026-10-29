import { useEffect, useRef, useState } from 'react';
import { getSalesStats, downloadSalesCsv } from '../../services/adminService';
import { errorText } from '../../api/api';
import { SalesTrendChart, ShareList } from './SalesCharts';
import './Admin.css';

const TOP = 5; // 공연 순위 개수

const PAYMENT_METHOD = { CARD: '카드', TRANSFER: '계좌이체', EASY_PAY: '간편결제', UNKNOWN: '미확인' };

const won = (v) => `${Number(v ?? 0).toLocaleString()}원`;

// Date → 'YYYY-MM-DD'
// (toISOString()은 UTC 기준이라 한국 시간 오전 9시 전에는 하루 전 날짜가 나와서 직접 만든다)
const toDateText = (date) => {
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${m}-${d}`;
};

const addDays = (date, n) => new Date(date.getFullYear(), date.getMonth(), date.getDate() + n);

// 빠른 기간 선택 (오늘 기준)
const PRESETS = [
  { key: '7d', label: '최근 7일', range: (t) => ({ from: addDays(t, -6), to: t, unit: 'DAY' }) },
  { key: '30d', label: '최근 30일', range: (t) => ({ from: addDays(t, -29), to: t, unit: 'DAY' }) },
  { key: 'month', label: '이번 달', range: (t) => ({ from: new Date(t.getFullYear(), t.getMonth(), 1), to: t, unit: 'DAY' }) },
  { key: '12m', label: '최근 12개월', range: (t) => ({ from: new Date(t.getFullYear(), t.getMonth() - 11, 1), to: t, unit: 'MONTH' }) },
];

const presetSearch = (key) => {
  const { from, to, unit } = PRESETS.find((p) => p.key === key).range(new Date());
  return { from: toDateText(from), to: toDateText(to), unit };
};

export default function SalesStats() {
  const [preset, setPreset] = useState('7d');                 // 직접 날짜를 고르면 '' (탭 선택 해제)
  const [search, setSearch] = useState(() => presetSearch('7d'));
  const [stats, setStats] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [downloading, setDownloading] = useState(false);   // 엑셀 다운로드 중

  // 엑셀(CSV) 다운로드: 지금 화면의 기간·단위 그대로 (요약·추이·공연 순위 상위 20·장르별·결제수단별)
  const handleDownload = async () => {
    try {
      setDownloading(true);
      await downloadSalesCsv(search);
    } catch (e) {
      alert('다운로드에 실패했습니다. ' + errorText(e));
    } finally {
      setDownloading(false);
    }
  };

  // 기간을 빠르게 바꿀 때 늦게 도착한 예전 응답이 화면을 덮어쓰지 않도록 (예매 관리와 같은 방식)
  const requestIdRef = useRef(0);

  useEffect(() => {
    const requestId = ++requestIdRef.current;
    const isLatest = () => requestId === requestIdRef.current;

    const load = async () => {
      try {
        setLoading(true);
        setError('');
        const data = await getSalesStats({ ...search, top: TOP });
        if (isLatest()) setStats(data);
      } catch (e) {
        if (isLatest()) setError(errorText(e));
      } finally {
        if (isLatest()) setLoading(false);
      }
    };
    load();
  }, [search]);

  const choosePreset = (key) => {
    setPreset(key);
    setSearch(presetSearch(key));
  };

  // 날짜·단위는 고르는 즉시 조회 (날짜 칸을 지운 경우는 무시)
  const changeSearch = (name, value) => {
    if (!value) return;
    setPreset('');
    setSearch((prev) => ({ ...prev, [name]: value }));
  };

  const summary = stats?.summary;

  // 요약 카드 4개 (대시보드 카드와 같은 모양)
  const cards = summary
    ? [
      {
        label: '순매출',
        value: won(summary.netAmount),
        sub: `총 결제 ${won(summary.grossAmount)} · 환불 ${won(summary.refundAmount)}`,
      },
      {
        label: '결제 예매',
        value: `${summary.paidBookingCount.toLocaleString()}건`,
        sub: `판매 좌석 ${summary.soldSeatCount.toLocaleString()}석`,
      },
      {
        label: '객단가',
        value: won(summary.avgOrderAmount),
        sub: '총 결제 ÷ 결제 예매',
      },
      {
        label: '취소',
        value: `${summary.cancelledBookingCount.toLocaleString()}건`,
        sub: `환불 대기 ${won(summary.refundPendingAmount)}`,
      },
    ]
    : [];

  return (
    <section className="admin-page">
      <p className="admin-breadcrumb">관리자 › 매출 통계</p>
      <div className="admin-page-header">
        <h1>매출 통계</h1>
        <div className="admin-page-actions">
          <button
            type="button"
            className="admin-btn admin-btn-lg"
            onClick={handleDownload}
            disabled={downloading || loading}
            title="지금 기간의 매출 통계를 CSV(엑셀)로 받습니다"
          >
            {downloading ? '내려받는 중...' : '엑셀 다운로드'}
          </button>
        </div>
      </div>

      {/* 기간 선택 */}
      <div className="admin-card">
        <div className="admin-card-body admin-filter">
          <div className="admin-field">
            빠른 선택
            <div className="admin-tabs admin-sales-presets" role="tablist" aria-label="빠른 기간 선택">
              {PRESETS.map((p) => (
                <button
                  key={p.key}
                  type="button"
                  role="tab"
                  className="admin-tab"
                  aria-selected={preset === p.key}
                  onClick={() => choosePreset(p.key)}
                >
                  {p.label}
                </button>
              ))}
            </div>
          </div>
          <div className="admin-field">
            결제일
            <div className="admin-date-range">
              <input
                type="date"
                aria-label="결제일 시작"
                value={search.from}
                max={search.to}
                onChange={(e) => changeSearch('from', e.target.value)}
              />
              <span>~</span>
              <input
                type="date"
                aria-label="결제일 종료"
                value={search.to}
                min={search.from}
                onChange={(e) => changeSearch('to', e.target.value)}
              />
            </div>
          </div>
          <label className="admin-field">
            단위
            <select value={search.unit} onChange={(e) => changeSearch('unit', e.target.value)}>
              <option value="DAY">일별</option>
              <option value="MONTH">월별</option>
            </select>
          </label>
        </div>
      </div>

      {error && <p className="admin-message admin-error">매출 통계를 불러오지 못했습니다. {error}</p>}
      {!stats && loading && <p className="admin-message">불러오는 중...</p>}

      {/* 다시 조회하는 동안에는 이전 결과를 흐리게 보여줌 (화면이 깜빡이지 않도록) */}
      {stats && !error && (
        <div className={loading ? 'admin-sales-loading' : undefined} aria-busy={loading}>
          <ul className="dashboard-cards">
            {cards.map((card) => (
              <li key={card.label} className="dashboard-card">
                <span className="dashboard-card-label">{card.label}</span>
                <strong className="dashboard-card-value">{card.value}</strong>
                <span className="dashboard-card-sub">{card.sub}</span>
              </li>
            ))}
          </ul>

          <div className="dashboard-panel admin-sales-trend">
            <SalesTrendChart trend={stats.trend ?? []} unit={stats.unit} />
          </div>

          <div className="dashboard-tables">
            {/* 공연별 순위 */}
            <div className="dashboard-panel">
              <div className="dashboard-panel-header">
                <h2>공연별 매출 순위 <small>상위 {TOP}개</small></h2>
              </div>
              <div className="admin-table-wrap">
                <table className="admin-table">
                  <thead>
                    <tr>
                      <th className="text-center">순위</th>
                      <th>공연</th>
                      <th className="text-right">순매출</th>
                      <th className="text-right">예매</th>
                      <th className="text-right">좌석</th>
                    </tr>
                  </thead>
                  <tbody>
                    {stats.topPerformances.length === 0 ? (
                      <tr>
                        <td colSpan={5} className="admin-empty">선택한 기간에 매출이 없습니다.</td>
                      </tr>
                    ) : (
                      stats.topPerformances.map((p) => (
                        <tr key={p.performanceId}>
                          <td className="text-center">{p.rank}</td>
                          <td>
                            {p.performanceName}
                            {p.genre && <small className="admin-sales-genre">{p.genre}</small>}
                          </td>
                          <td className="text-right nowrap">{won(p.netAmount)}</td>
                          <td className="text-right nowrap">{p.bookingCount.toLocaleString()}건</td>
                          <td className="text-right nowrap">{p.soldSeatCount.toLocaleString()}석</td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </div>

            {/* 장르별 · 결제수단별 비중 */}
            <div className="dashboard-panel">
              <div className="dashboard-panel-header">
                <h2>매출 비중 <small>순매출 기준</small></h2>
              </div>
              <ShareList title="장르별" items={stats.genres ?? []} />
              <ShareList
                title="결제수단별"
                items={stats.paymentMethods ?? []}
                labelOf={(v) => PAYMENT_METHOD[v] ?? v}
              />
            </div>
          </div>
        </div>
      )}
    </section>
  );
}