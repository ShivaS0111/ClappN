package biz.craftline.server.feature.businesstype.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.feature.businesstype.api.dto.BusinessServiceDTO;
import biz.craftline.server.feature.businesstype.api.mapper.BusinessServiceDTOMapper;
import biz.craftline.server.feature.businesstype.api.request.AddNewBusinessServiceRequest;
import biz.craftline.server.feature.businesstype.api.request.SearchRequest;
import biz.craftline.server.feature.businesstype.api.request.SearchServiceByBusinessRequest;
import biz.craftline.server.feature.businesstype.domain.model.BusinessService;
import biz.craftline.server.feature.businesstype.domain.model.BusinessType;
import biz.craftline.server.feature.businesstype.domain.service.BusinessServicesService;
import biz.craftline.server.feature.businesstype.domain.service.BusinessTypeService;
import biz.craftline.server.util.APIResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/business-service")
public class BusinessServiceController {

    @Autowired
    private BusinessServiceDTOMapper mapper;

    @Autowired
    private BusinessServicesService service;

    @Autowired
    private BusinessTypeService businessTypeService;


    @GetMapping("/{serviceId}")
    @RequirePermission("service.read")
    public ResponseEntity<APIResponse<BusinessServiceDTO>> getById(@PathVariable("serviceId") Long serviceId) {
        BusinessService bs = service.findById(serviceId).orElseThrow( () -> new IllegalArgumentException("Invalid Business Service ID: " + serviceId));
        if (bs == null) {
            return APIResponse.success(null);
        }
        return APIResponse.success(mapper.toDTO(bs));
    }

    @DeleteMapping("/{serviceId}")
    @RequirePermission("service.delete")
    public ResponseEntity<Void> delete(@PathVariable("serviceId") Long serviceId) {
        service.deleteServiceById(serviceId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/list")
    @RequirePermission("service.read")
    public ResponseEntity<APIResponse<List<BusinessServiceDTO>>> list() {
        List<BusinessService> list = service.findAll();
        return APIResponse.success(convertToDTOList(list));
    }

    @GetMapping("/listByBusinessType/{businessTypeId}")
    @RequirePermission("service.read")
    public ResponseEntity<APIResponse<List<BusinessServiceDTO>>> listByBusinessType(
            @PathVariable Long businessTypeId) {
        List<BusinessService> list = service.findByBusinessTypeId(businessTypeId);
        return APIResponse.success(convertToDTOList(list));
    }

    @GetMapping("/listByBusiness/{businessId}")
    @RequirePermission("service.read")
    public ResponseEntity<APIResponse<List<BusinessServiceDTO>>> listByBusiness(
            @PathVariable Long businessId) {
        List<BusinessService> list = service.findByBusinessId(businessId);
        return APIResponse.success(convertToDTOList(list));
    }

    @PostMapping("/search")
    @RequirePermission("service.read")
    public ResponseEntity<APIResponse<List<BusinessServiceDTO>>> search(
            @RequestBody SearchRequest search) {
        List<BusinessService> list = service.findBySearch(search.keyword());
        System.out.println("===>Keyword: " + search.keyword() + ", resp:  " + list);
        return APIResponse.success(convertToDTOList(list));
    }

    @PostMapping("/search-by-business-type")
    @RequirePermission("service.read")
    public ResponseEntity<APIResponse<List<BusinessServiceDTO>>> searchServiceByBusiness(
            @RequestBody SearchServiceByBusinessRequest request) {
        List<BusinessService> list = service.searchByKeywordAndBusinessType(request.business_type_id(), request.keyword());
        return APIResponse.success(convertToDTOList(list));
    }

    @PostMapping
    @RequirePermission("service.create")
    public ResponseEntity<APIResponse<BusinessServiceDTO>> add(@RequestBody AddNewBusinessServiceRequest dto) {
        BusinessService bs = service.save(mapper.toDomain(dto));
        return APIResponse.success(mapper.toDTO(bs));
    }

    @PutMapping("/{id}")
    @RequirePermission("service.update")
    public ResponseEntity<APIResponse<BusinessServiceDTO>> update(@PathVariable("id") Long id, @RequestBody AddNewBusinessServiceRequest dto) {
        BusinessService businessService = mapper.toDomain(dto);
        businessService.setId(id);
        BusinessService bs = service.update(businessService);
        return APIResponse.success(mapper.toDTO(bs));
    }

    @PostMapping("/add-all2")
    @RequirePermission("service.create")
    public ResponseEntity<APIResponse<List<BusinessServiceDTO>>> addAll2(
            @RequestBody List<AddNewBusinessServiceRequest> request) {

        List<Long> businessTypeIds = request.stream()
                .map(dto -> dto.getBusinessTypeId() != null ? dto.getBusinessTypeId()
                        : (dto.getBusinessTypeIds() != null && !dto.getBusinessTypeIds().isEmpty()
                        ? dto.getBusinessTypeIds().get(0) : null))
                .toList();
        Map<Long, BusinessType> businessTypeMap = businessTypeService.findAllByIds(businessTypeIds)
                .stream()
                .collect(Collectors.toMap(BusinessType::getId, Function.identity()));

        List<BusinessServiceDTO> list = new ArrayList<>();
        for (AddNewBusinessServiceRequest dto: request){
            try {
                BusinessService bs = mapper.toDomain(dto);
                bs.setBusinessType(businessTypeMap.get( dto.getBusinessTypeId()));
                list.add(mapper.toDTO(service.save(bs)));
            }catch (Exception e){ e.printStackTrace();}
        }
        return APIResponse.success(list);
    }

    @PostMapping("/add-all")
    @RequirePermission("service.create")
    public ResponseEntity<APIResponse<List<BusinessServiceDTO>>> addAll(
            @RequestBody List<AddNewBusinessServiceRequest> requests) {

        Map<Long, BusinessType> businessTypeMap = businessTypeService
                .findAllByIds(requests.stream()
                        .map(dto -> dto.getBusinessTypeId() != null ? dto.getBusinessTypeId()
                                : (dto.getBusinessTypeIds() != null && !dto.getBusinessTypeIds().isEmpty()
                                ? dto.getBusinessTypeIds().get(0) : null))
                        .toList())
                .stream()
                .collect(Collectors.toMap(BusinessType::getId, Function.identity()));

        List<BusinessService> servicesList = requests.stream()
                .map(request -> {
                    try {
                        BusinessService domain = mapper.toDomain(request);
                        domain.setBusinessType(businessTypeMap.get(request.getBusinessTypeId()));
                        return domain;
                    } catch (Exception e) {
                        e.printStackTrace(); // You may want to log this properly instead
                        return null; // Or handle errors differently
                    }
                })
                .filter(Objects::nonNull)
                .toList();
        List<BusinessService> result = service.save(servicesList);
        return APIResponse.success( result!=null?result.parallelStream().map(mapper::toDTO).toList(): new ArrayList<>());
    }

    @PostMapping("/add-all1")
    @RequirePermission("service.create")
    public ResponseEntity<APIResponse<List<BusinessServiceDTO>>> add(@RequestBody List<BusinessServiceDTO> list) {
        List<BusinessService> services = list.stream().map(item -> mapper.toDomain(item)).toList();
        return APIResponse.success(convertToDTOList(service.save(services)));
    }

    private List<BusinessServiceDTO> convertToDTOList(List<BusinessService> list) {
        return list.parallelStream().map(mapper::toDTO).toList();
    }
}

