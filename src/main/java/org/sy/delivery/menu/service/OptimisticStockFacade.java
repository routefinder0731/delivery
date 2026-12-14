package org.sy.delivery.menu.service;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.sy.delivery.common.BusinessException;
import org.sy.delivery.common.ErrorCode;

/**
 * 낙관적 락 재시도 퍼사드 (테스트 비교용).
 * 주문 재고 차감은 비관적 락(MenuService.decreaseStock)을 쓴다. ADR-0007 참고.
 * 재시도는 매번 새 트랜잭션이어야 하므로, 트랜잭션이 없는 이 클래스에서 서비스를 다시 호출한다.
 */
@Component
@RequiredArgsConstructor
public class OptimisticStockFacade {

    private static final int MAX_RETRY_COUNT = 100;
    private final MenuService menuService;

    public void decreaseStock(Long menuId, int quantity) throws InterruptedException{
        for(int i = 0; i < MAX_RETRY_COUNT; i++) {
            try {
                menuService.decreaseStockWithOptimisticLock(menuId, quantity);
                return;
            } catch (ObjectOptimisticLockingFailureException e) {
                Thread.sleep(10);
            }
        }
        throw new BusinessException(ErrorCode.STOCK_CONFLICT);
    }



}
