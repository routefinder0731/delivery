package org.sy.delivery.menu.service;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.sy.delivery.common.BusinessException;
import org.sy.delivery.common.ErrorCode;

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
