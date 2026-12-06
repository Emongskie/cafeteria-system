package ph.kapengbarako.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ph.kapengbarako.dto.ApiDtos.SupplyDto;
import ph.kapengbarako.dto.ApiDtos.SupplyInput;
import ph.kapengbarako.entity.ActivityLog;
import ph.kapengbarako.entity.SupplyItem;
import ph.kapengbarako.repository.ActivityLogRepository;
import ph.kapengbarako.repository.SupplyRepository;

@Service
public class SupplyService {
    private final SupplyRepository supplies; private final ActivityLogRepository activities; private final Clock clock;
    public SupplyService(SupplyRepository supplies, ActivityLogRepository activities, Clock clock) { this.supplies=supplies; this.activities=activities; this.clock=clock; }
    @Transactional(readOnly=true) public List<SupplyDto> list(){return supplies.findAllByOrderByNameAsc().stream().map(SupplyService::dto).toList();}
    @Transactional public SupplyDto create(SupplyInput input){var item=supplies.save(new SupplyItem(input.name().trim(),input.unit().trim(),input.quantity(),input.reorderAt()));activities.save(new ActivityLog("Added supply: "+item.getName(),Instant.now(clock)));return dto(item);}
    @Transactional public SupplyDto update(long id, SupplyInput input){var item=supplies.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Supply not found"));item.update(input.name().trim(),input.unit().trim(),input.quantity(),input.reorderAt());activities.save(new ActivityLog("Updated supply: "+item.getName(),Instant.now(clock)));return dto(item);}
    @Transactional public void delete(long id){var item=supplies.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Supply not found"));supplies.delete(item);activities.save(new ActivityLog("Removed supply: "+item.getName(),Instant.now(clock)));}
    private static SupplyDto dto(SupplyItem item){return new SupplyDto(item.getId(),item.getName(),item.getUnit(),item.getQuantity(),item.getReorderAt(),item.getUpdatedAt());}
}
