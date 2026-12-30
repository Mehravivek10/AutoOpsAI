import { Box, Stack, Typography } from '@mui/material'

export default function Brand() {
  return (
    <Stack direction="row" alignItems="center" spacing={1.2}>
      <Box aria-hidden="true" sx={{
        width: 30, height: 30, borderRadius: '8px', display: 'grid', placeItems: 'center',
        bgcolor: 'primary.main', color: 'primary.contrastText', fontWeight: 900, fontSize: 16,
      }}>A</Box>
      <Typography fontWeight={800} letterSpacing="-0.025em">AutoOpsAI</Typography>
    </Stack>
  )
}
