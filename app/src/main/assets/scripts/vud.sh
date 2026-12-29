#!/system/bin/sh
_switch="${VUD_SWITCH:-0}"
_type="${VUD_TYPE:-rw}"
_imgfile="${VUD_IMGFILE:-}"

[ -n "$MASS_FUNC" ] || { echo "当前设备不支持虚拟U盘（未找到 mass_storage）" >&2; exit 1; }
[ -n "$CONFIG_DIR" ] || { echo "未找到 USB 配置目录" >&2; exit 1; }

_unlink_all() {
  find "$CONFIG_DIR" -maxdepth 1 -type l -print0 2>/dev/null | xargs -0 -r rm -f -- 2>/dev/null
}

# 首次开启前记录原本连接的功能（MTP 等），关闭时恢复
_save_orig() {
  if [ ! -f "$VUD_STATE/orig_functions" ]; then
    ls "$CONFIG_DIR" 2>/dev/null | grep -v 'mass_storage' > "$VUD_STATE/orig_functions"
  fi
}

_restore_orig() {
  if [ -f "$VUD_STATE/orig_functions" ]; then
    while IFS= read -r _name; do
      [ -n "$_name" ] || continue
      [ -e "$GADGET_DIR/functions/$_name" ] || continue
      [ -e "$CONFIG_DIR/$_name" ] || ln -s "$GADGET_DIR/functions/$_name" "$CONFIG_DIR/$_name" 2>/dev/null
    done < "$VUD_STATE/orig_functions"
    rm -f "$VUD_STATE/orig_functions"
  else
    # 没有记录时兜底：把除 mass_storage 外的功能重新连回去
    for _p in "$GADGET_DIR"/functions/*; do
      [ -e "$_p" ] || continue
      _name="$(basename "$_p")"
      case "$_name" in
        mass_storage*) continue ;;
      esac
      [ -e "$CONFIG_DIR/$_name" ] || ln -s "$_p" "$CONFIG_DIR/$_name" 2>/dev/null
    done
  fi
}

disable_vud() {
  vud_unbind
  _unlink_all
  echo '' > "$MASS_PATH/lun.0/file" 2>/dev/null
  echo '0' > "$MASS_PATH/lun.0/removable" 2>/dev/null
  echo '0' > "$MASS_PATH/lun.0/ro" 2>/dev/null
  echo '0' > "$MASS_PATH/lun.0/cdrom" 2>/dev/null
  echo '' > "$MASS_PATH/lun.0/inquiry_string" 2>/dev/null
  _restore_orig
  vud_bind
  set_prop sys.usb.config mtp
  set_prop sys.usb.state mtp
  save_state VUDtype ""
  save_state imgfile ""
  echo "虚拟U盘已关闭"
}

enable_vud() {
  [ -n "$_imgfile" ] || { echo "请选择镜像文件" >&2; exit 1; }
  [ -f "$_imgfile" ] || { echo "镜像文件不存在: $_imgfile" >&2; exit 1; }

  _cur="$(cat "$MASS_PATH/lun.0/file" 2>/dev/null)"
  if [ -n "$_cur" ]; then
    disable_vud
  fi

  _save_orig
  vud_unbind
  _unlink_all
  ln -s "$MASS_PATH" "$CONFIG_DIR/$MASS_FUNC" 2>/dev/null || {
    echo "虚拟U盘启动失败! 无法创建功能链接" >&2
    exit 1
  }

  echo '' > "$MASS_PATH/lun.0/file" 2>/dev/null
  if [ "$_type" = "ro" ]; then _ro=1; else _ro=0; fi
  echo "$_ro" > "$MASS_PATH/lun.0/ro" 2>/dev/null
  echo '0' > "$MASS_PATH/lun.0/cdrom" 2>/dev/null
  echo '1' > "$MASS_PATH/lun.0/removable" 2>/dev/null
  echo '1' > "$MASS_PATH/lun.0/nofua" 2>/dev/null

  _oem="$(cat "$GADGET_DIR/strings/0x409/manufacturer" 2>/dev/null)"
  echo "${_oem}_TimeVUD" > "$MASS_PATH/lun.0/inquiry_string" 2>/dev/null

  echo "$_imgfile" > "$MASS_PATH/lun.0/file" 2>/dev/null || {
    echo "写入镜像路径失败!" >&2
    exit 1
  }

  set_prop sys.usb.config mtp
  set_prop sys.usb.state mtp
  sleep 0.2
  vud_bind

  save_state imgfile "$_imgfile"
  save_state VUDtype "$_type"
  echo "虚拟U盘已启动: $(basename "$_imgfile")（$_type）"
}

if [ "$_switch" = "0" ]; then
  disable_vud
else
  enable_vud
fi
