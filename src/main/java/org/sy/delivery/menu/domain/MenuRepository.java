package org.sy.delivery.menu.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface MenuRepository extends JpaRepository<Menu, Long> {
    List<Menu> findAllByStoreId(Long storeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Menu m where m.id = :menuId")
    Optional<Menu> findByIdForUpdate(@Param("menuId") Long menuId);



    // 비교용: 재고가 충분할 때만 DB에서 바로 차감한다.
    // 수정된 행 수를 돌려준다(0이면 재고 부족). ADR-0007
    @Modifying(clearAutomatically = true)
    @Query("""
            update  Menu m
            set     m.stock = m.stock - :quantity,
                    m.version = m.version + 1
            where   m.id = :menuId
            and     m.stock >= :quantity
            """)
    int decreaseStockIfEnough(@Param("menuId") Long menuId, @Param("quantity") int quantity);

    // 비교용: 재고가 0이면 품절로 바꾼다. ADR-0007
    @Modifying(clearAutomatically = true)
    @Query("""
        update  Menu m
        set     m.status = :soldOut
        where   m.id = :menuId
        and     m.stock = 0
        """)
    int markSoldOutIfEmpty(@Param("menuId") Long menuId, @Param("soldOut") MenuStatus soldOut);
}