package com.autoops.cloud;

import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class GcpCloudAdapter implements CloudProviderAdapter {
  public String provider(){ return "GCP"; }
  public List<CloudResource> discoverResources(String credentials){
    if (credentials == null || credentials.isBlank()) return List.of();
    throw new UnsupportedOperationException("Google Cloud SDK credential discovery is not configured");
  }
}

