package com.autoops.cloud;

import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class AzureCloudAdapter implements CloudProviderAdapter {
  public String provider(){ return "AZURE"; }
  public List<CloudResource> discoverResources(String credentials){
    if (credentials == null || credentials.isBlank()) return List.of();
    throw new UnsupportedOperationException("Azure SDK credential discovery is not configured");
  }
}

