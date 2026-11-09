package kr.co.ticketon.payment.entity;

/** READY 결제 전 / PAID 완료 / FAILED 실패 / CANCELLED 결제 전 취소 / REFUNDED 환불 */
public enum PaymentStatus { READY, PAID, FAILED, CANCELLED, REFUNDED }
