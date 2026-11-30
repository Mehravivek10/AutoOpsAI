package com.autoops.cloud;

import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class AwsCloudAdapter implements CloudProviderAdapter {
  public String provider(){ return "AWS"; }
  public List<CloudResource> discoverResources(String credentials){
    if (credentials == null || credentials.isBlank()) return List.of();
    throw new UnsupportedOperationException("AWS SDK credential discovery is not configured");
  }
}

