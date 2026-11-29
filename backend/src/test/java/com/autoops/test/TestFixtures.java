package com.autoops.test;

import com.autoops.entity.ResourceEntity;
import com.autoops.entity.User;
import com.autoops.constants.ResourceType;

import java.util.UUID;

public final class TestFixtures {
    private TestFixtures() {}

    public static ResourceEntity sampleWebsiteResource(UUID id, Long userId) {
        ResourceEntity r = new ResourceEntity();
        r.setId(id == null ? UUID.randomUUID() : id);
        r.setUserId(userId);
        r.setResourceName("Example Site");
        r.setResourceType(ResourceType.WEBSITE);
        r.setResourceUrl("https://example.com");
        return r;
    }

    public static ResourceEntity sampleApiResource(UUID id, Long userId) {
        ResourceEntity r = new ResourceEntity();
        r.setId(id == null ? UUID.randomUUID() : id);
        r.setUserId(userId);
        r.setResourceName("Example API");
        r.setResourceType(ResourceType.API);
        r.setResourceUrl("https://api.example.com/v1");
        return r;
    }

    public static User sampleUser(Long id, String username) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setPassword("pwd");
        return u;
    }
}

