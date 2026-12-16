package org.sy.delivery.common;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // 공통
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "잘못된 요청입니다."),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 경로를 찾을 수 없습니다."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요."),

    // 회원/인증
    DUPLICATE_EMAIL(HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 일치하지 않습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "다시 로그인해 주세요."),

    // 가게/메뉴
    STORE_NOT_FOUND(HttpStatus.NOT_FOUND, "가게를 찾을 수 없습니다."),
    MENU_NOT_FOUND(HttpStatus.NOT_FOUND, "메뉴를 찾을 수 없습니다."),
    MENU_SOLD_OUT(HttpStatus.CONFLICT, "품절된 메뉴입니다."),
    MENU_OUT_OF_STOCK(HttpStatus.CONFLICT, "재고가 없어 판매 중으로 바꿀 수 없습니다."),

    // 장바구니
    CART_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "장바구니에 해당 메뉴가 없습니다."),
    CART_STORE_MISMATCH(HttpStatus.CONFLICT, "장바구니에는 한 가게의 메뉴만 담을 수 있습니다."),
    CART_QUANTITY_EXCEEDED(HttpStatus.BAD_REQUEST, "한 메뉴는 최대 99개까지 담을 수 있습니다."),

    // 주문
    CART_EMPTY(HttpStatus.BAD_REQUEST, "장바구니가 비어 있습니다."),
    STORE_CLOSED(HttpStatus.CONFLICT, "영업 중인 가게가 아닙니다."),
    DELIVERY_AREA_NOT_SUPPORTED(HttpStatus.CONFLICT, "배달할 수 없는 지역입니다."),
    BELOW_MIN_ORDER_AMOUNT(HttpStatus.CONFLICT, "최소 주문 금액보다 적습니다."),
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "주문을 찾을 수 없습니다."),
    ORDER_NOT_CANCELABLE(HttpStatus.CONFLICT, "취소할 수 없는 주문 상태입니다."),
    ORDER_STATUS_NOT_CHANGEABLE(HttpStatus.CONFLICT, "주문 상태를 변경할 수 없습니다."),

    // 재고
    STOCK_NOT_ENOUGH(HttpStatus.CONFLICT, "재고가 부족합니다."),
    STOCK_CONFLICT(HttpStatus.CONFLICT, "주문이 몰려 처리하지 못했습니다. 다시 시도해 주세요."),

    // 동시 수정
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT, "다른 요청이 먼저 수정했습니다. 다시 시도해 주세요."),

    // 결제
    ORDER_NOT_PAYABLE(HttpStatus.CONFLICT, "결제할 수 없는 주문 상태입니다."),
    PAYMENT_FAILED(HttpStatus.BAD_GATEWAY, "결제에 실패했습니다. 다시 시도해 주세요."),
    IDEMPOTENCY_KEY_MISMATCH(HttpStatus.CONFLICT, "이미 다른 요청에 사용된 키입니다."),

    ;


    private final HttpStatus status;
    private final String message;

}
