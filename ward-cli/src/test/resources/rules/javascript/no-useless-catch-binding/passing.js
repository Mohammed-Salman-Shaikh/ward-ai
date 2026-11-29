try {
  load();
} catch (error) {
  log(error);
}
try {
  run();
} catch {
  retry();
}
try {
  run();
} catch (err) {
  console.log(`failed: ${err}`);
}
