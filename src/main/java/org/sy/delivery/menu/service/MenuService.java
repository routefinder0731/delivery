package org.sy.delivery.menu.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.sy.delivery.common.BusinessException;
import org.sy.delivery.common.ErrorCode;
import org.sy.delivery.common.id.SnowflakeIdGenerator;
import org.sy.delivery.menu.domain.Menu;
import org.sy.delivery.menu.domain.MenuRepository;
import org.sy.delivery.menu.domain.MenuStatus;
import org.sy.delivery.menu.dto.MenuCreateRequest;
import org.sy.delivery.menu.dto.MenuInfo;
import org.sy.delivery.menu.dto.MenuResponse;
import org.sy.delivery.menu.dto.MenuStatusRequest;
import org.sy.delivery.menu.dto.MenuUpdateRequest;
import org.sy.delivery.store.service.StoreService;

import java.util.Collection;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MenuService {

    private final MenuRepository menuRepository;
    private final StoreService storeService;
    private final SnowflakeIdGenerator idGenerator;

    // 메뉴를 등록한다 (재고가 없으면 품절로 시작)
    @Transactional
    public MenuResponse register(Long ownerId, Long storeId, MenuCreateRequest request) {
        storeService.checkOwner(ownerId, storeId);
        Menu menu = new Menu(
                idGenerator.nextId(),
                storeId,
                request.name(),
                request.price(),
                request.stock()
        );
        menuRepository.save(menu);
        return MenuResponse.from(menu);
    }

    // 메뉴의 이름·가격·재고를 수정한다
    @Transactional
    public MenuResponse update(Long ownerId, Long storeId, Long menuId, MenuUpdateRequest request) {
        storeService.checkOwner(ownerId, storeId);
        Menu menu = getMenuOfStore(storeId, menuId);
        menu.update(request.name(), request.price(), request.stock());
        return MenuResponse.from(menu);
    }

    // 판매 상태를 변경한다 (ON_SALE ↔ SOLD_OUT)
    @Transactional
    public MenuResponse changeStatus(Long ownerId, Long storeId, Long menuId, MenuStatusRequest request) {
        storeService.checkOwner(ownerId, storeId);
        Menu menu = getMenuOfStore(storeId, menuId);
        switch (request.status()) {
            case SOLD_OUT -> menu.markSoldOut();
            case ON_SALE -> menu.markOnSale();
        }
        return MenuResponse.from(menu);
    }

    // 가게의 메뉴 목록을 조회한다 (고객용, 품절 메뉴 포함)
    public List<MenuResponse> getMenus(Long storeId) {
        storeService.checkExists(storeId);
        return menuRepository.findAllByStoreId(storeId).stream()
                .map(MenuResponse::from)
                .toList();
    }

    // 메뉴 하나의 정보를 조회한다 (다른 서비스에서 사용, 없으면 404)
    public MenuInfo getMenuInfo(Long menuId) {
        Menu menu = menuRepository.findById(menuId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MENU_NOT_FOUND));
        return MenuInfo.from(menu);
    }

    // 여러 메뉴의 정보를 한 번에 조회한다 (장바구니 조회용)
    public List<MenuInfo> getMenuInfos(Collection<Long> menuIds) {
        return menuRepository.findAllById(menuIds).stream()
                .map(MenuInfo::from)
                .toList();
    }

    // 주문 재고 차감
    // (비관적 락: SELECT ... FOR UPDATE로 같은 메뉴는 한 번에 하나씩 차감한다. ADR-0007)
    @Transactional
    public void decreaseStock(Long menuId, int quantity) {
        // 비관적 락으로 변경
        Menu menu = menuRepository.findByIdForUpdate(menuId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MENU_NOT_FOUND));
        menu.decreaseStock(quantity);
    }

    // 메뉴를 조회하고, 이 가게의 메뉴인지 확인한다
    private Menu getMenuOfStore(Long storeId, Long menuId) {
        Menu menu = menuRepository.findById(menuId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MENU_NOT_FOUND));
        if (!menu.belongsTo(storeId)) {
            throw new BusinessException(ErrorCode.MENU_NOT_FOUND);
        }
        return menu;
    }

    // 비교용: 낙관적 락(@Version)으로 차감한다.
    // 재시도는 OptimisticStockFacade가 맡는다. 주문에서는 사용하지 않는다(ADR-0007)
    @Transactional
    public void decreaseStockWithOptimisticLock(Long menuId, int quantity) {
        Menu menu = menuRepository.findById(menuId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MENU_NOT_FOUND));
        menu.decreaseStock(quantity);
    }

    // 비교용: 조회 없이 조건부 UPDATE로 차감한다.
    // 주문에서는 사용하지 않는다(ADR-0007)
    @Transactional
    public void decreaseStockWithConditionalUpdate(Long menuId, int quantity) {
        if (quantity <= 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        int updated = menuRepository.decreaseStockIfEnough(menuId, quantity);
        if (updated <= 0) {
            throw new BusinessException(ErrorCode.STOCK_NOT_ENOUGH);
        }
        menuRepository.markSoldOutIfEmpty(menuId, MenuStatus.SOLD_OUT);
    }

    // 취소 등으로 재고를 되돌린다.
    @Transactional
    public void increaseStock(Long menuId, int quantity) {
        Menu menu = menuRepository.findByIdForUpdate(menuId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MENU_NOT_FOUND));
        menu.increaseStock(quantity);
    }
}
