#!/system/bin/sh
echo "VUD_UID=$(id -u)"

if [ -n "$MASS_FUNC" ]; then
  echo "VUD_SUPPORT=1"
else
  echo "VUD_SUPPORT=0"
fi

if vud_linked; then
  echo "VUD_SWITCH=1"
  _f="$(read_state imgfile)"
  [ -n "$_f" ] || _f="$(cat "$MASS_PATH/lun.0/file" 2>/dev/null)"
  echo "VUD_STATUS=正在运行: $(basename "$_f")"
else
  echo "VUD_SWITCH=0"
  echo "VUD_STATUS=当前未启动"
fi

echo "VUD_IMGFILE=$(read_state imgfile)"
echo "VUD_TYPE=$(read_state VUDtype)"

_mf="$(getprop sys.TimeVUD.MountFlag 2>/dev/null | grep -v '^$')"
echo "VUD_MOUNTFLAG=$_mf"
if [ -n "$_mf" ]; then
  echo "VUD_MOUNTINFO=已挂载 $_mf 到 /mnt/TimeVUD"
else
  echo "VUD_MOUNTINFO=可把 IMG 镜像挂载到本地进行读写"
fi
echo "VUD_MOUNTIMG=$(read_state mountimgfile)"
