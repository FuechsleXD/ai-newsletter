// Sets the theme before React renders, so the page does not flash in the wrong colors.
// External file instead of an inline script: the Content-Security-Policy allows only 'self'.
;(function () {
  var theme = null
  try {
    theme = window.localStorage.getItem('newsdigest.theme')
  } catch (e) {
    theme = null
  }
  if (theme !== 'light' && theme !== 'dark') {
    theme = window.matchMedia && window.matchMedia('(prefers-color-scheme: light)').matches ? 'light' : 'dark'
  }
  document.documentElement.classList.toggle('dark', theme === 'dark')
  document.documentElement.dataset.theme = theme
})()
