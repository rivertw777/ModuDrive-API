-- Reverts 01 after measuring. Run by scenario.sh down after dropping the extension, then postgres restarts.
alter system reset shared_preload_libraries;
alter system reset pg_stat_statements.track_utility;
