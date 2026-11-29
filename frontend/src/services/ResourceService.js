import ApiClient from './api/ApiClient'
import { API_ENDPOINTS } from './api/ApiEndpoints'

const ResourceService = {
  onboardResource: (payload) => ApiClient.post(API_ENDPOINTS.RESOURCES, payload),
  listResources: () => ApiClient.get(API_ENDPOINTS.RESOURCES),
}

export default ResourceService

