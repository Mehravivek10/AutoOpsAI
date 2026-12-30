export const sourcePresets = [
  {
    id: 'open-meteo',
    name: 'Delhi weather',
    source: 'Open-Meteo',
    description: 'Temperature, humidity and wind from the current weather model.',
    url: 'https://api.open-meteo.com/v1/forecast?latitude=28.6139&longitude=77.2090&current=temperature_2m,relative_humidity_2m,wind_speed_10m&timezone=GMT&timeformat=unixtime',
    interval: 300,
    feedChecks: {
      freshness: { path: '/current/time', maxAgeSeconds: 1800 },
      fields: [
        { path: '/current/temperature_2m', type: 'NUMBER' },
        { path: '/current/relative_humidity_2m', type: 'NUMBER', min: 0, max: 100 },
        { path: '/current/wind_speed_10m', type: 'NUMBER', min: 0 },
      ],
    },
  },
  {
    id: 'usgs',
    name: 'Global earthquakes',
    source: 'USGS',
    description: 'Count and magnitudes of earthquakes at magnitude 4.5 or above in the past day.',
    url: 'https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson',
    interval: 300,
  },
  {
    id: 'github',
    name: 'GitHub Docs repository',
    source: 'GitHub',
    description: 'Repository statistics including stars, forks and open issues.',
    url: 'https://api.github.com/repos/github/docs',
    interval: 900,
  },
  {
    id: 'world-bank',
    name: 'India population',
    source: 'World Bank',
    description: 'The latest available annual population figure.',
    url: 'https://api.worldbank.org/v2/country/IND/indicator/SP.POP.TOTL?format=json&mrnev=1',
    interval: 3600,
  },
]
