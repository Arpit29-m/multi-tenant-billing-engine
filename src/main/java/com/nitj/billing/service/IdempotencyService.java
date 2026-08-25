package com.nitj.billing.service;

import com.nitj.billing.model.IdempotencyRecord;
import com.nitj.billing.repository.IdempotencyRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class IdempotencyService {
    @Autowired
    private IdempotencyRepository idempotencyRepository;
    public Optional<IdempotencyRecord> getRecord(String key){
        return idempotencyRepository.findByIdempotencyKey(key);
    }
    @Transactional
    public IdempotencyRecord saveRecord(String key, String path, String responsePayload, int status){
        IdempotencyRecord record=new IdempotencyRecord();
        record.setIdempotencyKey(key);
        record.setRequestPath(path);
        record.setResponseStatus(status);
        record.setResponsePayload(responsePayload);
        return idempotencyRepository.save(record);
    }
}

