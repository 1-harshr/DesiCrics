package com.harsh.desicrics.api

// Stats.
//
//   GET /players/{id}/stats?season=&format=&tz=        → CareerStats (season is a year; format a FormatFilter)
//   GET /stats/compare?a=&b=&season=&format=&tz=       → List<CareerStats>, a then b
//   GET /leaderboards?scope=&id=&metric=&season=&tz=   → List<LeaderboardRow>, best first
//       tz is the caller's IANA time zone, so a season is the year where they are (Asia/Kolkata when left out)
//       scope CITY (id: the city; the caller's own by default), TOURNAMENT (id: the tournament), FRIENDS
