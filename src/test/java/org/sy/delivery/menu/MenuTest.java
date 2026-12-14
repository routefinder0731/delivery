package org.sy.delivery.menu;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sy.delivery.common.BusinessException;
import org.sy.delivery.common.ErrorCode;
import org.sy.delivery.menu.domain.Menu;
import org.sy.delivery.menu.domain.MenuStatus;

import static org.assertj.core.api.Assertions.*;

class MenuTest {

    @Test
    @DisplayName("재고 1에서 1개를 차감하면 재고가 0이 되고 품절된다")
    void decreaseLastStock() {
        Menu menu = new Menu(1L, 1L, "후라이드", 18000, 1);

        menu.decreaseStock(1);

        assertThat(menu.getStock()).isZero();
        assertThat(menu.getStatus()).isEqualTo(MenuStatus.SOLD_OUT);
    }

    @Test
    @DisplayName("재고 1에서 2개를 차감하면 STOCK_NOT_ENOUGH 예외")
    void decreaseMoreThanStock() {
        Menu menu = new Menu(1L, 1L, "후라이드", 18000, 1);
        assertThatThrownBy(() -> menu.decreaseStock(2))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.STOCK_NOT_ENOUGH);
    }

    @Test
    @DisplayName("수량 0을 차감하면 INVALID_INPUT 예외")
    void decreaseZeroStock() {
        Menu menu = new Menu(1L, 1L, "후라이드", 18000, 1);

        assertThatThrownBy(() -> menu.decreaseStock(0))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_INPUT);
    }
}