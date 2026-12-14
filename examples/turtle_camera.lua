

local cam = peripheral.wrap("right") or peripheral.wrap("left")
if not cam then
  print("No vista_turtle_camera peripheral found - equip a viewfinder first!")
  return
end

print("Feed id:", cam.getFeedId())
if cam.linkCassette() then
  print("Hollow cassette #" .. turtle.getSelectedSlot() .. " linked to this camera.")
  print("Take it out and put it in a TV/projector to watch the feed.")
else
  print("No hollow cassette in selected slot #" .. turtle.getSelectedSlot())
end

cam.setZoom(4)
for yaw = 0, 360, 5 do
  cam.setLocalYaw(yaw)
  sleep(0.1)
end
cam.setLocalYaw(0)

turtle.forward()
cam.setPitch(-10)
