package org.sy.delivery.store.service;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.sy.delivery.common.BusinessException;
import org.sy.delivery.common.ErrorCode;
import org.sy.delivery.common.config.CacheConfig;
import org.sy.delivery.common.id.SnowflakeIdGenerator;
import org.sy.delivery.store.dto.StoreInfo;
import org.sy.delivery.store.domain.Store;
import org.sy.delivery.store.domain.StoreCategory;
import org.sy.delivery.store.domain.StoreRepository;
import org.sy.delivery.store.domain.StoreStatus;
import org.sy.delivery.store.dto.DeliveryAreaRequest;
import org.sy.delivery.store.dto.DeliveryAreaResponse;
import org.sy.delivery.store.dto.StoreCreateRequest;
import org.sy.delivery.store.dto.StoreResponse;
import org.sy.delivery.store.dto.StoreStatusRequest;
import org.sy.delivery.store.dto.StoreUpdateRequest;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StoreService {

    private final StoreRepository storeRepository;
    private final SnowflakeIdGenerator idGenerator;

    // 가게 등록 ( 새 가게는 CLOSED : 메뉴 주문 전엔 가게 등록 CLOSED )
    @Transactional
    public StoreResponse register(Long ownerId, StoreCreateRequest request) {

        Store store = new Store(
                idGenerator.nextId(),
                ownerId,
                request.name(),
                request.category(),
                request.minOrderAmount(),
                request.deliveryFee()
        );

        storeRepository.save(store);
        return StoreResponse.from(store);
    }

    // 가게 목록 조회
    public List<StoreResponse> getMyStores(Long ownerId) {
        return storeRepository.findAllByOwnerId(ownerId).stream()
                .map(StoreResponse::from)
                .toList();
    }

    // 이름,최소주문금액,배달비 변경
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.STORES_IN_DONG, allEntries = true)
    public StoreResponse update(Long ownerId, Long storeId, StoreUpdateRequest request) {
        Store store = getOwnedStore(ownerId, storeId);
        store.update(request.name(), request.minOrderAmount(), request.deliveryFee());
        return StoreResponse.from(store);
    }

    // 영업 상태 변경
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.STORES_IN_DONG, allEntries = true)
    public StoreResponse changeStatus(Long ownerId, Long storeId, StoreStatusRequest request) {
        Store store = getOwnedStore(ownerId, storeId);
        switch (request.status()) {
            case OPEN -> store.open();
            case CLOSED -> store.close();
        }
        return StoreResponse.from(store);
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.STORES_IN_DONG, allEntries = true)
    public DeliveryAreaResponse changeDeliveryAreas(Long ownerId, Long storeId, DeliveryAreaRequest request) {
        Store store = getOwnedStore(ownerId, storeId);
        store.changeDeliveryAreas(request.dongCodes());
        return DeliveryAreaResponse.from(store);
    }

    // 우리 동네로 배달되는 영업 중인 가게 목록 (고객용)
    @Cacheable(cacheNames = CacheConfig.STORES_IN_DONG,
            key = "#dongCode + ':' + (#category ?: 'ALL')")
    public List<StoreResponse> getStoresInDong(String dongCode, StoreCategory category) {
        return storeRepository.findAllInDong(dongCode, StoreStatus.OPEN, category)
                .stream()
                .map(StoreResponse::from)
                .toList();

    }

    // 요청한 사장님의 가게인지 확인 (다른 서비스에서 사용)
    public void checkOwner(Long ownerId, Long storeId) {
        getOwnedStore(ownerId, storeId);
    }

    // 가게가 있는지 확인 (없으면 404)
    public void checkExists(Long storeId) {
        if (!storeRepository.existsById(storeId)) {
            throw new BusinessException(ErrorCode.STORE_NOT_FOUND);
        }
    }

    // 가게 정보를 조회한다 (다른 서비스에서 사용, 없으면 404)
    public StoreInfo getStoreInfo(Long storeId) {
        Store store = storeRepository.findById(storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STORE_NOT_FOUND));
        return StoreInfo.from(store);
    }

    // 가게 조회 및 요청자의 가게인지 확인 (남의 가게 403)
    private Store getOwnedStore(Long ownerId, Long storeId) {
        Store store = storeRepository.findById(storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STORE_NOT_FOUND));
        if (!store.isOwnedBy(ownerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return store;
    }
}
